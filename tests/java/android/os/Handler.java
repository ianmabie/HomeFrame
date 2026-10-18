package android.os;
import java.util.*;
/** Queue UI callbacks, matching the worker/UI separation without launching Android. */
public class Handler {
    private final Queue<Runnable> queue = new ArrayDeque<>();
    public boolean post(Runnable runnable) { queue.add(runnable); return true; }
    public final Map<Runnable,Long> delays=new IdentityHashMap<>();
    private final Set<Runnable> delayed = Collections.newSetFromMap(new IdentityHashMap<Runnable,Boolean>());
    public boolean postDelayed(Runnable runnable, long delay) { delayed.add(runnable);delays.put(runnable,delay); return true; }
    public boolean hasCallback(Runnable runnable) { return queue.contains(runnable) || delayed.contains(runnable); }
    public void removeCallbacks(Runnable runnable) { queue.remove(runnable); delayed.remove(runnable);delays.remove(runnable); }
    public void removeCallbacksAndMessages(Object token) { queue.clear(); delayed.clear();delays.clear(); }
    public void drain() { while (!queue.isEmpty()) queue.remove().run(); }
}
