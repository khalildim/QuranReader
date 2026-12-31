package org.quranreader.ui;

import java.awt.*;
import java.awt.event.*;
import java.io.*;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.text.*;

/** The reminder of the mushaf design: green and gold frame, Quran type and a line that shows the time left. */
final class MushafPopupPanel extends JPanel {
    private static final Color FRAME=Color.decode("#184d2b"),GOLD=Color.decode("#ffcb5e");
    /** Diameter of the rounded corners. */
    static final int CORNER=36;
    private static Font quran,kufi;
    private final DuaPopup.Content content;
    private final Color paper,ink,muted,rest,leaf;
    private final JLabel hint;
    private final JComponent line;
    private boolean held,read;
    private double left=1;
    private int seconds;

    /** Null when the font cannot be read; the popup then uses the system's type. */
    private static Font load(String file) {
        try(InputStream stream=MushafPopupPanel.class.getResourceAsStream("/fonts/"+file)) {
            return stream==null?null:Font.createFont(Font.TRUETYPE_FONT,stream);
        } catch(IOException|FontFormatException e){e.printStackTrace();return null;}
    }
    private static synchronized Font quran(){if(quran==null)quran=load("ScheherazadeNew-Regular.ttf");return quran;}
    private static synchronized Font kufi(){if(kufi==null)kufi=load("ReaderKufi.ttf");return kufi;}
    static Font type(String text,float size) {
        var font=quran();return font!=null&&font.canDisplayUpTo(text)<0?font.deriveFont(size):new Font("Segoe UI",Font.PLAIN,Math.round(size*.85f));
    }
    private static Font heading(String text) {
        var font=kufi();return font!=null&&font.canDisplayUpTo(text)<0?font.deriveFont(22f):new Font("Segoe UI",Font.BOLD,19);
    }
    MushafPopupPanel(DuaPopup.Content content,int width,int screenHeight,Runnable dismiss) {
        super(new BorderLayout());this.content=content;boolean dark=content.dark();
        paper=Color.decode(dark?"#0e2417":"#fbfdfa");ink=Color.decode(dark?"#edf5ec":"#12291a");muted=Color.decode(dark?"#a9c2ae":"#4b6353");
        rest=Color.decode(dark?"#254733":"#dfeadf");leaf=Color.decode(dark?"#8fd19c":"#246b38");
        setBackground(paper);setOpaque(false);setBorder(new EmptyBorder(21,21,17,21));
        var in=getInsets();int inner=width-in.left-in.right;
        var direction=content.arabic()?ComponentOrientation.RIGHT_TO_LEFT:ComponentOrientation.LEFT_TO_RIGHT;

        var title=label(content.title(),GOLD,heading(content.title()),direction);
        title.setBackground(FRAME);title.setBorder(new EmptyBorder(8,16,10,16));
        var plate=new JPanel(new BorderLayout()){
            @Override protected void paintComponent(Graphics graphics) {
                var g=smooth(graphics);g.setColor(FRAME);g.fillRoundRect(0,0,getWidth(),getHeight(),12,12);
                g.setColor(GOLD);g.draw(new java.awt.geom.RoundRectangle2D.Double(3.5,3.5,getWidth()-7,getHeight()-7,7,7));g.dispose();
            }
        };
        plate.setOpaque(false);plate.add(title);

        var text=words(content.text(),type(content.text(),content.text().length()>220?22f:26f),ink,"dua-reminder-text",inner-16);
        text.setBorder(new EmptyBorder(4,8,4,8));text.setSize(inner,Short.MAX_VALUE);closeLines(text,inner-16);
        var source=words(content.source(),new Font("Segoe UI",Font.PLAIN,13),muted,"dua-reminder-source",inner-16);
        source.setComponentOrientation(direction);source.setBorder(new EmptyBorder(4,8,10,8));source.setSize(inner,Short.MAX_VALUE);
        source.setPreferredSize(new Dimension(inner,source.getPreferredSize().height));
        hint=label(" ",ink,new Font("Segoe UI Semibold",Font.PLAIN,14),direction);hint.setBorder(new EmptyBorder(8,6,0,6));hint.setName("dua-reminder-hint");
        line=new JComponent(){
            @Override protected void paintComponent(Graphics graphics) {
                var g=(Graphics2D)graphics.create();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(rest);g.fillRoundRect(0,0,getWidth(),6,6,6);
                int length=(int)Math.round(getWidth()*left);
                g.setColor(held?leaf:Color.decode("#d99a1c"));
                if(length>0)g.fillRoundRect(content.arabic()?getWidth()-length:0,0,length,6,6,6);
                g.dispose();
            }
        };
        line.setPreferredSize(new Dimension(inner,6));
        var countdown=new JPanel(new BorderLayout());countdown.setOpaque(false);countdown.add(line,BorderLayout.NORTH);countdown.add(hint,BorderLayout.SOUTH);
        var footer=new JPanel(new BorderLayout());footer.setOpaque(false);footer.add(source,BorderLayout.CENTER);footer.add(countdown,BorderLayout.SOUTH);

        var scroll=new JScrollPane(text);scroll.setName("dua-reminder-scroll");scroll.setBorder(null);scroll.setFocusable(false);
        scroll.setBackground(paper);scroll.getViewport().setBackground(paper);
        // Marks reach into the neighbouring line, so scrolling repaints the text instead of moving strips of it.
        scroll.getViewport().setScrollMode(JViewport.SIMPLE_SCROLL_MODE);
        var bar=scroll.getVerticalScrollBar();bar.setUI(new SlimBar(Color.decode("#6e9a7d"),paper));bar.setPreferredSize(new Dimension(12,0));bar.setBorder(null);bar.setUnitIncrement(24);
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        // The policy is fixed once measured: a bar shown as needed narrows the text and can appear and disappear in turn.
        int fixed=in.top+in.bottom+plate.getPreferredSize().height+footer.getPreferredSize().height;
        int most=Math.max(1,Math.min(250,screenHeight-32-fixed)),height=text.getPreferredSize().height+2;
        scroll.setVerticalScrollBarPolicy(height>most?ScrollPaneConstants.VERTICAL_SCROLLBAR_ALWAYS:ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER);
        scroll.setPreferredSize(new Dimension(inner,Math.min(most,height)));

        add(plate,BorderLayout.NORTH);add(scroll,BorderLayout.CENTER);add(footer,BorderLayout.SOUTH);
        var click=new MouseAdapter(){@Override public void mouseClicked(MouseEvent event){dismiss.run();}};
        for(var component:new Component[]{this,plate,title,text,source,line,hint,footer,countdown})component.addMouseListener(click);
        state(false,content.seconds(),1);
    }
    private static Graphics2D smooth(Graphics graphics) {
        var g=(Graphics2D)graphics.create();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,RenderingHints.VALUE_STROKE_PURE);return g;
    }
    /** A gold line, a green frame and the page, each following the same rounded corner. */
    @Override protected void paintComponent(Graphics graphics) {
        var g=smooth(graphics);Color[] colors={GOLD,FRAME,paper};int[] insets={0,2,7};
        for(int i=0;i<3;i++) {
            int in=insets[i],round=CORNER-2*in;
            g.setColor(colors[i]);g.fillRoundRect(in,in,getWidth()-2*in,getHeight()-2*in,round,round);
        }
        g.dispose();
    }
    private static JTextPane words(String value,Font font,Color color,String name,int width) {
        var pane=new JTextPane();pane.setName(name);pane.setEditable(false);pane.setFocusable(false);pane.setOpaque(false);
        pane.setFont(font);pane.setForeground(color);
        // Automatic paragraph direction also supports personal duas entered in English.
        pane.setComponentOrientation(new java.text.Bidi(value,java.text.Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT).baseIsLeftToRight()
                ?ComponentOrientation.LEFT_TO_RIGHT:ComponentOrientation.RIGHT_TO_LEFT);
        pane.setText(value);
        var centre=new SimpleAttributeSet();StyleConstants.setAlignment(centre,StyleConstants.ALIGN_CENTER);
        pane.getStyledDocument().setParagraphAttributes(0,pane.getStyledDocument().getLength(),centre,false);
        return pane;
    }
    /**
     * Quran type leaves room for the tallest marks on every line, which pulls a short reminder apart. The lines come
     * as close as the marks of this text allow, and never closer than is comfortable to read.
     */
    private static void closeLines(JTextPane pane,int width) {
        var font=pane.getFont();if(font.getFamily().equals("Segoe UI")||pane.getText().isBlank())return;
        var metrics=pane.getFontMetrics(font);int natural=metrics.getHeight();
        var shape=new LineShape(font,width);double needed=shape.distance(pane.getText())+2;
        double line=Math.clamp(needed,font.getSize2D()*1.5,natural);
        var spacing=new SimpleAttributeSet();StyleConstants.setLineSpacing(spacing,(float)(line/natural-1));
        pane.getStyledDocument().setParagraphAttributes(0,pane.getStyledDocument().getLength(),spacing,false);
        // The last line is shortened as well; give back what its own letters use.
        int bottom=(int)Math.ceil(Math.max(0,shape.below-(metrics.getDescent()-(natural-line))));
        pane.setBorder(new EmptyBorder(4,8,6+bottom,8));
    }
    /** Finds how far apart the lines of a text must be for their letters and marks not to touch. */
    private static final class LineShape {
        private static final int BASE=120,HEIGHT=220;
        private final Font font;
        private final int width;
        /** How far the last line reaches below its baseline. */
        double below;
        LineShape(Font font,int width){this.font=font;this.width=width;}
        double distance(String value) {
            var context=new java.awt.font.FontRenderContext(null,true,false);int[] above=null;double needed=0;
            for(String paragraph:value.split("\\R")) {
                if(paragraph.isBlank())continue;
                var styled=new java.text.AttributedString(paragraph);styled.addAttribute(java.awt.font.TextAttribute.FONT,font);
                var breaker=new java.awt.font.LineBreakMeasurer(styled.getIterator(),context);
                while(breaker.getPosition()<paragraph.length()) {
                    var line=breaker.nextLayout(width);
                    var image=new java.awt.image.BufferedImage(width,HEIGHT,java.awt.image.BufferedImage.TYPE_BYTE_GRAY);
                    var g=smooth(image.createGraphics());line.draw(g,(width-line.getVisibleAdvance())/2,BASE);g.dispose();
                    int[] top=new int[width],low=new int[width];java.util.Arrays.fill(top,HEIGHT);java.util.Arrays.fill(low,-HEIGHT);below=0;
                    byte[] ink=((java.awt.image.DataBufferByte)image.getRaster().getDataBuffer()).getData();
                    for(int x=0;x<width;x++)for(int y=0;y<HEIGHT;y++)if((ink[y*width+x]&255)>60){top[x]=Math.min(top[x],y-BASE);low[x]=y-BASE;below=Math.max(below,y-BASE);}
                    if(above!=null)for(int x=0;x<width;x++)for(int near=Math.max(0,x-2);near<=Math.min(width-1,x+2);near++)
                        if(above[x]>-HEIGHT&&top[near]<HEIGHT)needed=Math.max(needed,above[x]-top[near]+1);
                    above=low;
                }
            }
            return needed;
        }
    }
    /** Swing measures some joined Arabic letters too narrow and then cuts the line, so the line is shaped before it is placed. */
    private static JLabel label(String value,Color color,Font font,ComponentOrientation direction) {
        var label=new JLabel(){
            @Override protected void paintComponent(Graphics graphics) {
                var g=(Graphics2D)graphics.create();
                if(isOpaque()){g.setColor(getBackground());g.fillRect(0,0,getWidth(),getHeight());}
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                if(!getText().isBlank()) {
                    boolean right=!getComponentOrientation().isLeftToRight();var in=getInsets();
                    var words=new java.text.AttributedString(getText());words.addAttribute(java.awt.font.TextAttribute.FONT,getFont());
                    words.addAttribute(java.awt.font.TextAttribute.RUN_DIRECTION,right);
                    var line=new java.awt.font.TextLayout(words.getIterator(),g.getFontRenderContext());
                    g.setColor(getForeground());
                    line.draw(g,right?getWidth()-in.right-line.getAdvance():in.left,
                            in.top+(getHeight()-in.top-in.bottom-line.getAscent()-line.getDescent())/2+line.getAscent());
                }
                g.dispose();
            }
        };
        label.putClientProperty("html.disable",true);label.setText(value);label.setForeground(color);label.setFont(font);
        label.setComponentOrientation(direction);return label;
    }
    /** A plain rounded thumb without arrow buttons. */
    private static final class SlimBar extends javax.swing.plaf.basic.BasicScrollBarUI {
        private final Color thumb,track;
        SlimBar(Color thumb,Color track){this.thumb=thumb;this.track=track;}
        private static JButton none(){var button=new JButton();button.setPreferredSize(new Dimension());return button;}
        @Override protected JButton createDecreaseButton(int orientation){return none();}
        @Override protected JButton createIncreaseButton(int orientation){return none();}
        @Override protected void paintTrack(Graphics g,JComponent bar,Rectangle area){g.setColor(track);g.fillRect(area.x,area.y,area.width,area.height);}
        @Override protected void paintThumb(Graphics graphics,JComponent bar,Rectangle area) {
            var g=(Graphics2D)graphics.create();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(thumb);g.fillRoundRect(area.x+2,area.y+2,area.width-4,area.height-4,8,8);g.dispose();
        }
    }
    /** The next message tells the reader that the reminder was counted. */
    void read(){read=!content.hints().read().isEmpty();seconds=-1;}
    void state(boolean held,int seconds,double left) {
        if(this.held!=held||this.seconds!=seconds||hint.getText().isBlank()) {
            hint.setText(held?read?content.hints().read():content.hints().held():content.hints().counting().replace("{0}",Integer.toString(seconds)));
            hint.setForeground(held?leaf:ink);
        }
        this.held=held;this.seconds=seconds;this.left=left;line.repaint();
    }
}
