package org.quranreader.ui;

import java.awt.*;
import java.awt.event.*;
import java.util.concurrent.atomic.*;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.*;
import javax.swing.border.*;

/** A non-focusable, unowned desktop window remains visible when JavaFX is minimized. */
public final class DesktopDuaPopup implements DuaPopup {
    private final Consumer<Throwable> failure;
    private final Supplier<Point> pointerPosition;
    private final AtomicBoolean closed=new AtomicBoolean();
    private final AtomicLong generation=new AtomicLong();
    // Swing objects are accessed only on the AWT event dispatch thread.
    private JWindow window;
    private Timer dismiss;
    private volatile Rectangle visibleBounds;
    private long remainingNanos,lastTickNanos;
    private boolean wasHovered;
    public DesktopDuaPopup(Consumer<Throwable> failure){this(failure,()->{
        var pointer=MouseInfo.getPointerInfo();return pointer==null?null:pointer.getLocation();
    });}
    DesktopDuaPopup(Consumer<Throwable> failure,Supplier<Point> pointerPosition){this.failure=failure;this.pointerPosition=pointerPosition;}

    @Override public void show(Content content) {
        long token=generation.incrementAndGet();
        SwingUtilities.invokeLater(()->{
            if(closed.get()||token!=generation.get())return;
            dispose();
            try {
                var pointer=MouseInfo.getPointerInfo();
                var config=(pointer==null?GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice():pointer.getDevice()).getDefaultConfiguration();
                Rectangle screen=new Rectangle(config.getBounds());
                Insets insets=Toolkit.getDefaultToolkit().getScreenInsets(config);
                screen.x+=insets.left;screen.y+=insets.top;
                screen.width-=insets.left+insets.right;screen.height-=insets.top+insets.bottom;
                int width=Math.min(440,Math.max(160,screen.width-32));
                Color background=Color.decode(content.dark()?"#1c3027":"#fcfcf8");
                Color foreground=Color.decode(content.dark()?"#e3ebe2":"#203d32");
                Color muted=Color.decode(content.dark()?"#a4b8aa":"#62766b");
                window=new JWindow(config);window.setName("dua-reminder");
                window.setFocusableWindowState(false);window.setAutoRequestFocus(false);
                window.setType(Window.Type.POPUP);window.setAlwaysOnTop(true);
                var panel=new JPanel(new BorderLayout(0,10));panel.setBackground(background);
                panel.setBorder(new CompoundBorder(new LineBorder(Color.decode("#32765c"),2),new EmptyBorder(14,16,12,16)));
                Insets padding=panel.getInsets();int contentWidth=width-padding.left-padding.right;
                var orientation=content.arabic()?ComponentOrientation.RIGHT_TO_LEFT:ComponentOrientation.LEFT_TO_RIGHT;
                var heading=label(content.title(),foreground,15,true);heading.setComponentOrientation(orientation);
                var text=new JTextArea(content.text());text.setName("dua-reminder-text");
                text.setFont(new Font("Segoe UI",Font.PLAIN,23));text.setLineWrap(true);text.setWrapStyleWord(true);
                text.setEditable(false);text.setFocusable(false);text.setBackground(background);text.setForeground(foreground);
                // Automatic paragraph bidi also supports personal duas entered in English.
                text.setComponentOrientation(new java.text.Bidi(content.text(),java.text.Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT).baseIsLeftToRight()
                        ?ComponentOrientation.LEFT_TO_RIGHT:ComponentOrientation.RIGHT_TO_LEFT);
                text.setBorder(null);text.setSize(contentWidth,Short.MAX_VALUE);
                var scroll=new JScrollPane(text);scroll.setBorder(null);scroll.setFocusable(false);
                scroll.setName("dua-reminder-scroll");
                scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
                var source=new JTextArea(content.source());source.setName("dua-reminder-source");
                source.setEditable(false);source.setFocusable(false);source.setLineWrap(true);source.setWrapStyleWord(true);
                source.setFont(new Font("Segoe UI",Font.PLAIN,12));source.setBackground(background);source.setForeground(muted);
                source.setComponentOrientation(orientation);source.setBorder(null);source.setSize(contentWidth,Short.MAX_VALUE);
                source.setPreferredSize(new Dimension(contentWidth,source.getPreferredSize().height));
                var hint=label(content.dismiss(),muted,12,false);hint.setComponentOrientation(orientation);
                var footer=new JPanel(new BorderLayout(0,5));footer.setOpaque(false);footer.add(source,BorderLayout.CENTER);footer.add(hint,BorderLayout.SOUTH);
                panel.add(heading,BorderLayout.NORTH);panel.add(scroll,BorderLayout.CENTER);panel.add(footer,BorderLayout.SOUTH);
                int fixedHeight=padding.top+padding.bottom+heading.getPreferredSize().height+footer.getPreferredSize().height+20;
                int maxTextHeight=Math.max(1,Math.min(220,screen.height-32-fixedHeight));
                // AS_NEEDED can oscillate: showing the bar narrows the wrapping area,
                // which changes JTextArea's preferred size during viewport layout.
                // Measure at the final border-adjusted width and fix the policy for
                // this reminder. Long text still scrolls; short text needs no bar.
                int textHeight=text.getPreferredSize().height+2;
                scroll.setVerticalScrollBarPolicy(textHeight>maxTextHeight
                        ?ScrollPaneConstants.VERTICAL_SCROLLBAR_ALWAYS:ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER);
                scroll.setPreferredSize(new Dimension(contentWidth,Math.min(maxTextHeight,Math.max(60,textHeight))));
                var click=new MouseAdapter(){@Override public void mouseClicked(MouseEvent event){dispose();}};
                for(var component:new Component[]{panel,heading,text,source,hint,footer})component.addMouseListener(click);
                window.setContentPane(panel);window.pack();
                window.setSize(width,Math.min(window.getHeight(),screen.height-32));
                window.setLocation(screen.x+screen.width-window.getWidth()-16,screen.y+screen.height-window.getHeight()-16);
                window.setVisible(true);
                visibleBounds=window.getBounds();remainingNanos=content.seconds()*1_000_000_000L;
                lastTickNanos=System.nanoTime();wasHovered=isHovered();
                // Check the whole window, including scrolling controls and gaps between children.
                dismiss=new Timer(100,e->tick());dismiss.start();
            } catch(RuntimeException e) {dispose();failure.accept(e);}
        });
    }
    private static JLabel label(String value,Color color,int size,boolean bold) {
        var label=new JLabel();label.putClientProperty("html.disable",true);label.setText(value);
        label.setForeground(color);label.setFont(new Font("Segoe UI",bold?Font.BOLD:Font.PLAIN,size));return label;
    }
    @Override public boolean isHovered(){
        Rectangle bounds=visibleBounds;Point pointer=pointerPosition.get();
        return bounds!=null&&pointer!=null&&bounds.contains(pointer);
    }
    private void tick(){
        long now=System.nanoTime();boolean hovered=isHovered();
        if(!hovered&&!wasHovered)remainingNanos-=now-lastTickNanos;
        lastTickNanos=now;wasHovered=hovered;
        if(remainingNanos<=0&&!hovered)dispose();
    }
    private void dispose(){visibleBounds=null;if(dismiss!=null){dismiss.stop();dismiss=null;}if(window!=null){window.dispose();window=null;}}
    @Override public void hide(){generation.incrementAndGet();SwingUtilities.invokeLater(this::dispose);}
    @Override public void close(){closed.set(true);hide();}
}
