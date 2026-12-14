package al.grupi11.cloudsim;

import java.util.*;
import org.cloudbus.cloudsim.*;
import org.cloudbus.cloudsim.power.*;

/**
 * IQR-MC control with a guard against duplicate migrations in one planning cycle.
 * Reserved hosts use occupancy for power state, matching the adaptive policy.
 * Legacy hosts retain the original CloudSim off/underload semantics.
 */
public final class IqrMcNoDuplicatePolicy
        extends PowerVmAllocationPolicyMigrationInterQuartileRange {
    private final Set<Host> reservedTargets=new HashSet<Host>();
    public IqrMcNoDuplicatePolicy(List<? extends Host> hosts) {
        this(hosts,new PowerVmSelectionPolicyMaximumCorrelation(
            new PowerVmSelectionPolicyMinimumMigrationTime()));
    }
    private IqrMcNoDuplicatePolicy(List<? extends Host> hosts,PowerVmSelectionPolicy mc) {
        super(hosts,mc,1.5,new PowerVmAllocationPolicyMigrationStaticThreshold(hosts,mc,0.7));
    }
    @Override public List<Map<String,Object>> optimizeAllocation(List<? extends Vm> vms) {
        reservedTargets.clear();
        return super.optimizeAllocation(vms);
    }
    @Override protected List<Map<String,Object>> getNewVmPlacement(
            List<? extends Vm> vms,Set<? extends Host> excluded) {
        List<Map<String,Object>> plan=super.getNewVmPlacement(vms,excluded);
        for(Map<String,Object> move:plan)reservedTargets.add((Host)move.get("host"));
        return plan;
    }
    @Override protected PowerHost getUnderUtilizedHost(Set<? extends Host> excluded) {
        Set<Host> safeExcluded=new HashSet<Host>(excluded);
        safeExcluded.addAll(reservedTargets);
        // Adapted from CloudSim's selection; occupied reserved hosts may have CPU zero.
        PowerHost best=null;
        double min=1;
        for(PowerHost host:this.<PowerHost>getHostList()) {
            if(safeExcluded.contains(host)) continue;
            if(host instanceof ReservedPowerHost && !host.getVmsMigratingIn().isEmpty()) continue;
            double utilization=host.getUtilizationOfCpu();
            boolean occupiedIdle=host instanceof ReservedPowerHost
                    && !host.getVmList().isEmpty() && utilization==0;
            if((utilization>0 || occupiedIdle) && utilization<min
                    && !areAllVmsMigratingOutOrAnyVmMigratingIn(host)) {
                min=utilization; best=host;
            }
        }
        return best;
    }
    @Override protected List<PowerHost> getSwitchedOffHosts() {
        return HostPowerState.switchedOff(getHostList());
    }
}
