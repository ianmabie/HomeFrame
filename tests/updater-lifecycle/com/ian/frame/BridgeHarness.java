package com.ian.frame;
import android.app.*;import android.content.*;
/** Executes production bridge receivers/lifecycle; trust is a test seam, not a crypto test. */
public class BridgeHarness {
 final FrameUpdaterBridge bridge;public boolean idle=true,ready=true;
 public BridgeHarness(){bridge=new FrameUpdaterBridge(new Activity(),new FrameUpdaterBridge.Host(){public boolean idle(){return idle;}public boolean ready(){return ready;}public boolean touch(android.view.MotionEvent e){return false;}public void opened(AlertDialog d){}public void closed(AlertDialog d){}}){boolean trusted(){return true;}};}
 public void resume(){bridge.resume();}public void pause(){bridge.pause();}
}
