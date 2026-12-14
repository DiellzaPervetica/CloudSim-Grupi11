package al.grupi11.cloudsim;

import java.util.*;
import org.cloudbus.cloudsim.Vm;
import org.cloudbus.cloudsim.power.PowerHost;

/** Two-rack circuit reservation abstraction (not a packet/pre-copy simulator).
 * Each link carries one migration at a time. Disjoint paths may run concurrently.
 * A migration reserves source/target uplinks and both ToRs, plus the core if crossing racks.
 */
public final class MigrationNetwork {
    public static final double HOST_MIGRATION_SHARE = 0.5;
    public static final double TOR_KBPS = 10000000;
    public final double coreKbps;
    private final int split;
    private final Map<String,Double> available = new HashMap<String,Double>();
    public final List<String> reservations = new ArrayList<String>();
    public MigrationNetwork(int hosts,double coreKbps) {
        if(hosts<=0 || coreKbps<=0) throw new IllegalArgumentException("network topology/capacity");
        this.coreKbps=coreKbps; split=(hosts+1)/2;
        reservations.add("vm_id,source_host,target_host,requested_s,start_s,end_s,rate_kbps,"
                +"source_used_bw_kbps,target_used_bw_kbps,vm_bw_kbps,source_uplink_kbps,target_uplink_kbps,links");
    }
    int rack(int host) { return host<split ? 0 : 1; }

    /**
     * Upper rate allowed by the shared VM/migration uplink reservation model.
     * A VM's own slot is excluded from competing endpoint reservations when it
     * is present there (including tentative planner placements). All other source
     * and target reservations remain protected. Unreserved endpoint headroom can
     * carry migration traffic, within the link limits.
     */
    public static double rateKbps(Vm vm,PowerHost source,PowerHost target,double coreKbps,int hostCount) {
        if(vm==null || source==null || target==null || source==target)
            throw new IllegalArgumentException("migration endpoints");
        if(coreKbps<=0 || hostCount<=0) throw new IllegalArgumentException("network capacity");
        long vmBw=vm.getCurrentRequestedBw();
        long sourceUsed=source.getBwProvisioner().getUsedBw();
        long targetUsed=target.getBwProvisioner().getUsedBw();
        long sourceVm=source.getVmList().contains(vm) ? vmBw : 0;
        long targetVm=target.getVmList().contains(vm) ? vmBw : 0;
        long sourceOther=Math.max(0,sourceUsed-sourceVm);
        long targetOther=Math.max(0,targetUsed-targetVm);
        double sourceAvailable=Math.max(0,source.getBw()-sourceOther);
        double targetAvailable=Math.max(0,target.getBw()-targetOther);
        double rate=Math.min(HOST_MIGRATION_SHARE*Math.min(source.getBw(),target.getBw()),
                Math.min(sourceAvailable,targetAvailable));
        rate=Math.min(rate,TOR_KBPS);
        int split=(hostCount+1)/2;
        boolean crossRack=(source.getId()<split)!=(target.getId()<split);
        if(crossRack) rate=Math.min(rate,coreKbps);
        return rate;
    }

    public double reserve(double now,Vm vm,PowerHost source,PowerHost target) {
        if(source==null || target==null || source==target)
            throw new IllegalArgumentException("migration endpoints");
        List<String> links=new ArrayList<String>();
        links.add("host"+source.getId()); links.add("host"+target.getId());
        int a=rack(source.getId()), b=rack(target.getId());
        links.add("rack"+a);
        if(a!=b) { links.add("rack"+b); links.add("core"); }
        long sourceUsed=source.getBwProvisioner().getUsedBw();
        long targetUsed=target.getBwProvisioner().getUsedBw();
        double rate=rateKbps(vm,source,target,coreKbps,split*2);
        if(!Double.isFinite(rate) || rate<=0)
            throw new IllegalStateException("Migration has no bandwidth after VM reservations");
        double start=now;
        for(String link:links) if(available.containsKey(link)) start=Math.max(start,available.get(link));
        double end=start+vm.getRam()*8000.0/rate+0.001;
        for(String link:links) available.put(link,end);
        reservations.add(String.format(Locale.US,"%d,%d,%d,%.6f,%.6f,%.6f,%.3f,%d,%d,%d,%d,%d,%s",
            vm.getId(),source.getId(),target.getId(),now,start,end,rate,sourceUsed,targetUsed,
            vm.getCurrentRequestedBw(),source.getBw(),target.getBw(),String.join(";",links)));
        return end-now;
    }
}
