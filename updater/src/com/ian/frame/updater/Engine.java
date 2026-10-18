package com.ian.frame.updater;

/** All side effects are explicit ports. INSTALLING is durable before root exec.
 * No result (including exit 0) substitutes for installed version readback. */
public final class Engine {
    public interface Ports {
        int installed() throws Exception;
        void download(Release r) throws Exception;
        void verify(Release r) throws Exception;
        boolean idleGrant(Release r) throws Exception;
        boolean approved(Release r) throws Exception;
        void install() throws Exception;
        void launch() throws Exception;
        boolean healthy(Release r) throws Exception;
        void ack(Release r, String phase) throws Exception;
        boolean enabled();
    }
    private final Journal j;
    private final Ports p;
    public Engine(Journal journal, Ports ports) { j=journal; p=ports; }
    private void active() throws java.io.IOException {
        if(!p.enabled()) throw new java.io.IOException("Cycle cancelled");
    }
    private void save() throws java.io.IOException { active(); j.save(); }
    /** Reconcile an already submitted install even when the gateway is offline/revoked.
     * This method cannot download, verify a new release, or invoke install. */
    public void recover(long now) throws Exception {
        if(!p.enabled() || j.installs==0 || j.phase.equals("HEALTHY")) return;
        int current=p.installed();
        if(current!=j.version) { j.phase="UNCERTAIN"; save(); return; }
        Release r=new Release(j.version,j.size,j.hash);
        j.phase="INSTALLED"; save();
        boolean installedAck=false;
        try { p.ack(r,"installed"); installedAck=true; } catch(Exception unavailable) { /* Local recovery does not depend on network. */ }
        boolean ready=p.healthy(r);
        if(ready && installedAck) {
            try { p.ack(r,"healthy"); j.phase="HEALTHY"; save(); } catch(Exception unavailable) { /* Retain pending health. */ }
        }
        if(!ready && now>=j.next && j.launches<3 && p.enabled()) {
            j.launches++; j.next=now+60000; save(); p.launch();
        }
    }
    public void tick(Release r, long now) throws Exception {
        if(!p.enabled() || r==null) return;
        int current=p.installed();
        if(current<0) { j.phase=j.installs>0?"UNCERTAIN":"HOLD"; save(); return; }
        if(j.installs>0 && current<j.version) { j.phase="UNCERTAIN"; save(); return; }
        if(r.version<j.highwater || r.version<current) return;
        if(r.version==j.version && (!r.hash.equals(j.hash) || r.size!=j.size)) { j.phase="HOLD"; save(); return; }
        if(r.version>j.highwater) {
            // An unresolved previous installer may still be running. A newer offer cannot clear it.
            if(j.phase.equals("INSTALLING") || j.phase.equals("UNCERTAIN")) return;
            j.version=r.version; j.size=r.size; j.hash=r.hash; j.highwater=r.version;
            j.phase="FETCH"; j.downloads=0; j.installs=0; j.launches=0; j.next=0; save();
        }
        if(j.version!=r.version) return;
        if(current==r.version) {
            if(j.installs==0) { j.phase="HOLD"; save(); return; } // no unapproved health claim
            if(j.phase.equals("HEALTHY")) return;
            j.phase="INSTALLED"; save(); p.ack(r,"installed");
            if(p.healthy(r)) { p.ack(r,"healthy"); j.phase="HEALTHY"; save(); return; }
            if(now>=j.next && j.launches<3 && p.enabled()) {
                j.launches++; j.next=now+60000; save(); p.launch();
            }
            return;
        }
        if(j.phase.equals("INSTALLING") || j.phase.equals("UNCERTAIN") || j.phase.equals("INSTALLED") || j.phase.equals("HEALTHY")) {
            j.phase="UNCERTAIN"; save(); return;
        }
        if(j.phase.equals("HOLD") || now<j.next || !p.enabled()) return;
        if(j.phase.equals("FETCH")) {
            if(j.downloads>=3) { j.phase="HOLD"; save(); return; }
            j.downloads++; j.next=now+backoff(j.downloads); save();
            try { p.download(r); active(); p.verify(r); active(); }
            catch(Exception e) { if(j.downloads>=3) j.phase="HOLD"; save(); return; }
            j.phase="READY"; j.next=0; save();
        }
        // Revocation/cancel and file substitution are checked again immediately before granting UI freeze.
        p.ack(r,"downloaded");
        if(!p.enabled()) return;
        p.verify(r);
        if(!p.idleGrant(r) || !p.enabled()) return;
        if(p.installed()!=current || current>=r.version) { j.phase="HOLD"; save(); return; }
        // Final exact policy read follows UI grant and installed-version readback.
        // Distributed revocation can still race this read and durable submission.
        if(!p.approved(r) || !p.enabled()) return;
        j.phase="INSTALLING"; j.installs=1; save();
        try { active(); p.install(); } finally { if(p.enabled()) { j.phase="UNCERTAIN"; save(); } }
    }
    public static long backoff(int attempt) { return Math.min(3600000L,60000L*(1L<<Math.min(6,Math.max(0,attempt-1)))); }
}
