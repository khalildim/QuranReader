package org.quranreader.ui;

import java.util.*;
import java.util.function.DoubleUnaryOperator;
import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.event.EventTarget;
import javafx.scene.*;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.input.*;

/** Scrolls with a soft start and stop. More scrolling during a movement extends it without a jerk. */
final class Glide extends AnimationTimer {
    /** How far the page moves for each unit reported by the mouse wheel. */
    static final double WHEEL=2.4;
    private static final double STIFFNESS=15;
    private final DoubleUnaryOperator mover;
    private double remaining,speed;
    private long last;
    private boolean running;

    /** The mover scrolls by a distance in pixels and returns how far it really went. */
    Glide(DoubleUnaryOperator mover){this.mover=mover;}
    /** Windows can be told not to animate; scrolling is then immediate. */
    static boolean allowed(){return !Platform.getPreferences().isReducedMotion();}
    boolean running(){return running;}
    void by(double distance) {
        if(!allowed()){mover.applyAsDouble(distance);return;}
        // Turning back answers at once instead of finishing the old direction first.
        if(remaining*distance<0){remaining=0;speed=0;}
        remaining+=distance;
        if(!running){running=true;last=0;start();}
    }
    void halt(){remaining=0;speed=0;if(running){running=false;stop();}}
    @Override public void handle(long now) {
        if(last==0){last=now;return;}
        // After a slow frame the page continues from where it is rather than leaping ahead.
        double time=Math.min(.034,(now-last)/1e9);last=now;
        double move=advance(time);
        double moved=mover.applyAsDouble(move);
        if(Math.abs(move)>1&&Math.abs(moved)<.01||Math.abs(remaining)<.4&&Math.abs(speed)<12)halt();
    }
    /** One step of a critically damped spring, which reaches its goal without swinging past it. */
    private double advance(double time) {
        double offset=-remaining,pull=(speed+STIFFNESS*offset)*time,decay=Math.exp(-STIFFNESS*time);
        double next=(offset+pull)*decay;speed=(speed-STIFFNESS*pull)*decay;remaining=-next;return next-offset;
    }

    /** Gives the wheel the same movement in every list and page below a node, except the Quran text, which has its own. */
    static void install(Node root) {
        var glides=new WeakHashMap<Node,Glide>();
        root.addEventFilter(MouseEvent.MOUSE_PRESSED,e->glides.values().forEach(Glide::halt));
        root.addEventFilter(ScrollEvent.SCROLL,e->{
            if(e.isDirect()||e.isShortcutDown()||e.isShiftDown()||e.getDeltaY()==0||!allowed())return;
            var target=scrollable(e.getTarget(),root);if(target==null)return;
            // The timer must not keep the node alive, or the weak map would never let go of it.
            var link=new java.lang.ref.WeakReference<>(target);
            glides.computeIfAbsent(target,node->new Glide(distance->scroll(link.get(),distance))).by(-e.getDeltaY()*WHEEL);e.consume();
        });
    }
    private static Node scrollable(EventTarget target,Node root) {
        Node found=null;
        for(var node=target instanceof Node n?n:null;node!=null&&node!=root;node=node.getParent()) {
            // The list inside the Quran page comes first on the way up, so look all the way.
            if(node instanceof MushafPage)return null;
            if(found==null&&(node instanceof VirtualFlow<?>||node instanceof ScrollPane pane&&room(pane)>0))found=node;
        }
        return found;
    }
    private static double room(ScrollPane pane) {
        return pane.getContent()==null?0:pane.getContent().getLayoutBounds().getHeight()-pane.getViewportBounds().getHeight();
    }
    private static double scroll(Node node,double distance) {
        if(node instanceof VirtualFlow<?> flow)return flow.scrollPixels(distance);
        if(!(node instanceof ScrollPane pane)||room(pane)<=0)return 0;
        double before=pane.getVvalue(),span=pane.getVmax()-pane.getVmin();
        pane.setVvalue(Math.clamp(before+distance/room(pane)*span,pane.getVmin(),pane.getVmax()));
        return (pane.getVvalue()-before)*room(pane)/span;
    }
}
