package al.grupi11.cloudsim;

import java.util.*;
import org.cloudbus.cloudsim.*;
import org.cloudbus.cloudsim.power.*;

/**
 * Robustness control: unchanged IQR-MC except that an overload destination
 * cannot become an underload source within that same planning cycle.
 * This isolates a duplicate-migration behavior of the reference implementation.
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
        return super.getUnderUtilizedHost(safeExcluded);
    }
}
