package al.grupi11.cloudsim;

import java.util.*;
import org.cloudbus.cloudsim.*;
import org.cloudbus.cloudsim.core.CloudSim;
import org.cloudbus.cloudsim.power.*;

/**
 * AEA-IQR-MC: project extension of CloudSim 3.0.3 IqrMc.
 * The simulator, IQR estimator and MC regression come from CloudSim.
 * New: causal forecast, bounded threshold, cooldown, placement score,
 * persistent low-load detection and an atomic consolidation/payback test.
 * Reference: Beloglazov & Buyya, doi:10.1002/cpe.1867.
 */
public class AdaptiveEnergyAwarePolicy
        extends PowerVmAllocationPolicyMigrationInterQuartileRange {
    public static final double ALPHA = 0.4;
    private final double cooldown;
    private final boolean prediction;
    private final AdaptiveConfig config;
    private final Map<Integer, Double> lastMigration = new HashMap<Integer, Double>();
    private final Map<Integer, Integer> lowStreak = new HashMap<Integer, Integer>();
    private final Map<Integer, Integer> sourceIds = new HashMap<Integer, Integer>();
    private final List<String> audit = new ArrayList<String>();
    private final Set<Host> overloadTargets = new HashSet<Host>();
    private final McWithCooldown selector;
    private boolean planning;

    public AdaptiveEnergyAwarePolicy(List<? extends Host> hosts, double cooldown, boolean prediction) {
        this(hosts,new AdaptiveConfig(cooldown,prediction));
    }
    public AdaptiveEnergyAwarePolicy(List<? extends Host> hosts, AdaptiveConfig config) {
        super(hosts, new PowerVmSelectionPolicyMaximumCorrelation(
                new PowerVmSelectionPolicyMinimumMigrationTime()), 1.5,
                new PowerVmAllocationPolicyMigrationStaticThreshold(hosts,
                    new PowerVmSelectionPolicyMinimumMigrationTime(), 0.7));
        this.config = config;
        this.cooldown = config.cooldown;
        this.prediction = config.prediction;
        selector = new McWithCooldown();
        setVmSelectionPolicy(selector);
        audit.add("time_s,vm_id,source_host,target_host,reason,migration_s");
    }

    public static double clamp(double x, double lo, double hi) {
        return Math.max(lo, Math.min(hi, x));
    }

    /** Newest history is at index zero. No future workload sample is accessed. */
    public static double forecast(double current, List<Double> newestFirst) {
        int n = Math.min(12, newestFirst.size());
        if (n < 2) return current;
        double ewma = newestFirst.get(n - 1);
        for (int i = n - 2; i >= 0; i--) ewma = ALPHA * newestFirst.get(i) + (1 - ALPHA) * ewma;
        double slope = Math.max(0, newestFirst.get(0) - newestFirst.get(1));
        return clamp(Math.max(current, ewma + 0.5 * slope), 0, 1);
    }

    public double predictedMips(Vm vm) {
        double current = vm.getCurrentRequestedTotalMips() / (vm.getMips() * vm.getNumberOfPes());
        if (!prediction || vm.isBeingInstantiated()) return vm.getCurrentRequestedTotalMips();
        return forecast(current, ((HistoryVm) vm).cpuHistory())
                * vm.getMips() * vm.getNumberOfPes();
    }

    public double predictedUtilization(PowerHost host) {
        double demand = 0;
        for (Vm vm : host.getVmList()) demand += predictedMips(vm);
        return demand / host.getTotalMips();
    }

    public double threshold(PowerHost host) {
        try {
            return clamp(1 - 1.5 * getHostUtilizationIqr((PowerHostUtilizationHistory) host), 0.65, 0.90);
        } catch (IllegalArgumentException insufficientHistory) {
            return 0.70;
        }
    }

    @Override protected boolean isHostOverUtilized(PowerHost host) {
        double upper = threshold(host);
        addHistoryEntry(host, upper);
        return predictedUtilization(host) > upper;
    }

    boolean ready(Vm vm) {
        Double last = lastMigration.get(vm.getId());
        return last == null || CloudSim.clock() - last >= cooldown;
    }

    public static double migrationSeconds(Vm vm, PowerHost target) {
        return vm.getRam() / (target.getBw() / (2.0 * 8000));
    }
    double expectedMigrationSeconds(Vm vm, PowerHost target) {
        Host source=vm.getHost();
        Integer originalSource=sourceIds.get(vm.getId());
        if(originalSource!=null) source=getHostList().get(originalSource);
        double rate;
        if(source==null) {
            // An unplaced VM appears only in direct planner probes or initial placement.
            // Price the known target and cross-rack ceiling without inventing a source load.
            rate=Math.min(MigrationNetwork.HOST_MIGRATION_SHARE*target.getBw(),
                    Math.min(target.getBw()-target.getBwProvisioner().getUsedBw(),
                            Math.min(MigrationNetwork.TOR_KBPS,config.migrationKbps)));
        } else {
            rate=MigrationNetwork.rateKbps(vm,(PowerHost)source,target,config.migrationKbps,getHostList().size());
        }
        if(rate<=0) return Double.POSITIVE_INFINITY;
        return vm.getRam()*8000.0/rate;
    }
    /** Conservative transfer-energy allowance for both heterogeneous endpoints. */
    double estimatedMigrationEnergy(Vm vm,PowerHost target) {
        Host source=vm.getHost();
        Integer originalSource=sourceIds.get(vm.getId());
        if(originalSource!=null) source=getHostList().get(originalSource);
        if(!(source instanceof PowerHost)) throw new IllegalStateException("Migration VM has no power host");
        return (((PowerHost)source).getMaxPower()+target.getMaxPower())
                * expectedMigrationSeconds(vm,target);
    }
    // Package-visible hooks let tests exercise the actual decision code.
    void recordMigration(Vm vm) { lastMigration.put(vm.getId(),CloudSim.clock()); }
    Vm selectVm(PowerHost host) { return selector.getVmToMigrate(host); }
    void setPlanning(boolean value) { planning=value; }
    void setSource(Vm vm, PowerHost host) { sourceIds.put(vm.getId(),host.getId()); }

    /** Identical initial placement for both policies; new score only during optimization. */
    @Override public PowerHost findHostForVm(Vm vm, Set<? extends Host> excluded) {
        if (!planning) return super.findHostForVm(vm, excluded);
        PowerHost best = null;
        double bestScore = Double.POSITIVE_INFINITY;
        for (PowerHost host : this.<PowerHost>getHostList()) {
            if (excluded.contains(host) || !host.isSuitableForVm(vm)) continue;
            double projected = predictedUtilization(host) + predictedMips(vm) / host.getTotalMips();
            if (projected > threshold(host)) continue;
            // Both endpoints include earlier tentative placements from this planning cycle.
            double allocatedMips = getUtilizationOfCpuMips(host);
            double current = clamp(allocatedMips / host.getTotalMips(), 0, 1);
            double after = clamp((allocatedMips + vm.getCurrentRequestedTotalMips())
                    / host.getTotalMips(), 0, 1);
            double deltaPower = host.getPowerModel().getPower(after) - host.getPowerModel().getPower(current);
            // An empty host requires its idle power as well as the incremental CPU power.
            if (host.getVmList().isEmpty()) deltaPower += host.getPowerModel().getPower(0);
            double risk = Math.pow(projected / threshold(host), 4);
            double score = deltaPower / host.getMaxPower() + config.riskWeight * risk
                    + config.durationWeight * expectedMigrationSeconds(vm, host) / 300.0;
            if (score < bestScore) { bestScore = score; best = host; }
        }
        return best;
    }

    @Override public List<Map<String, Object>> optimizeAllocation(List<? extends Vm> vms) {
        sourceIds.clear();
        overloadTargets.clear();
        for (Vm vm : vms) if (vm.getHost() != null) sourceIds.put(vm.getId(), vm.getHost().getId());
        for (PowerHost host : this.<PowerHost>getHostList()) {
            boolean low = !host.getVmList().isEmpty() && predictedUtilization(host) < config.lowLoad;
            lowStreak.put(host.getId(), low ? value(lowStreak, host.getId()) + 1 : 0);
        }
        planning = true;
        List<Map<String, Object>> plan;
        try { plan = super.optimizeAllocation(vms); }
        finally { planning = false; }
        Set<Integer> seen = new HashSet<Integer>();
        for (Map<String, Object> move : plan) {
            Vm vm = (Vm) move.get("vm");
            PowerHost target = (PowerHost) move.get("host");
            if (!seen.add(vm.getId())) throw new IllegalStateException("Duplicate VM migration");
            Integer source = sourceIds.get(vm.getId());
            if (source == null || source == target.getId()) throw new IllegalStateException("Invalid migration");
            lastMigration.put(vm.getId(), CloudSim.clock());
            String reason = value(lowStreak, source) >= 2 ? "consolidation" : "overload";
            audit.add(String.format(Locale.US, "%.3f,%d,%d,%d,%s,%.6f",
                    CloudSim.clock(), vm.getId(), source, target.getId(), reason,
                    expectedMigrationSeconds(vm, target)));
        }
        return plan;
    }

    private static int value(Map<Integer, Integer> map, int key) {
        return map.containsKey(key) ? map.get(key) : 0;
    }

    @Override protected List<Map<String,Object>> getNewVmPlacement(
            List<? extends Vm> vms, Set<? extends Host> excluded) {
        List<Map<String,Object>> plan = super.getNewVmPlacement(vms, excluded);
        for (Map<String,Object> move : plan) overloadTargets.add((Host)move.get("host"));
        return plan;
    }

    @Override protected List<PowerHost> getSwitchedOffHosts() {
        return HostPowerState.switchedOff(getHostList());
    }

    /** Only a persistently low host whose VMs have finished cooling can be emptied. */
    @Override protected PowerHost getUnderUtilizedHost(Set<? extends Host> excluded) {
        PowerHost best = null;
        double min = config.lowLoad;
        for (PowerHost host : this.<PowerHost>getHostList()) {
            if (excluded.contains(host) || overloadTargets.contains(host) || value(lowStreak, host.getId()) < 2
                    || host.getVmList().isEmpty() || !host.getVmsMigratingIn().isEmpty()) continue;
            boolean eligible = true;
            for (Vm vm : host.getVmList()) if (vm.isInMigration() || !ready(vm)) eligible = false;
            double u = predictedUtilization(host);
            boolean hasDemand = u > 0 || (u == 0 && host instanceof ReservedPowerHost);
            if (eligible && hasDemand && u < min) { min = u; best = host; }
        }
        return best;
    }

    /** Keep the parent all-or-nothing packing, then reject moves with no energy payback. */
    @Override protected List<Map<String, Object>> getNewVmPlacementFromUnderUtilizedHost(
            List<? extends Vm> vms, Set<? extends Host> excluded) {
        Map<Integer, Double> beforePower = new HashMap<Integer, Double>();
        for (PowerHost host : this.<PowerHost>getHostList())
            beforePower.put(host.getId(), modeledPower(host));
        List<Map<String, Object>> plan = super.getNewVmPlacementFromUnderUtilizedHost(vms, excluded);
        if (plan.isEmpty()) return plan;
        int source = sourceIds.get(vms.get(0).getId());
        double sourcePower = beforePower.get(source);
        Set<PowerHost> targets = new HashSet<PowerHost>();
        double migrationEnergy = 0;
        for (Map<String, Object> move : plan) {
            PowerHost target = (PowerHost) move.get("host");
            targets.add(target);
            migrationEnergy += estimatedMigrationEnergy((Vm)move.get("vm"),target);
        }
        double increment = 0;
        for (PowerHost target : targets) increment += modeledPower(target) - beforePower.get(target.getId());
        if ((sourcePower - increment) * config.horizon <= migrationEnergy) {
            for (Map<String, Object> move : plan) ((Host) move.get("host")).vmDestroy((Vm) move.get("vm"));
            plan.clear();
        }
        return plan;
    }

    private double modeledPower(PowerHost host) {
        return host.getVmList().isEmpty() ? 0 : host.getPowerModel().getPower(clamp(predictedUtilization(host), 0, 1));
    }

    public List<String> getAudit() { return Collections.unmodifiableList(audit); }

    /** MC = maximum multiple-regression R-squared, with MMT fallback on the eligible set. */
    private final class McWithCooldown extends PowerVmSelectionPolicyMaximumCorrelation {
        McWithCooldown() { super(new PowerVmSelectionPolicyMinimumMigrationTime()); }
        @Override public Vm getVmToMigrate(PowerHost host) {
            List<PowerVm> candidates = new ArrayList<PowerVm>();
            double requested = 0;
            for (Vm vm : host.getVmList()) requested += vm.getCurrentRequestedTotalMips();
            boolean emergency = requested / host.getTotalMips() > 1.0;
            for (PowerVm vm : host.<PowerVm>getVmList())
                if (!vm.isInMigration() && (emergency || ready(vm))) candidates.add(vm);
            if (candidates.isEmpty()) return null;
            try {
                if (candidates.size() < 2) return candidates.get(0);
                int n = getMinUtilizationHistorySize(candidates);
                double[][] data = new double[candidates.size()][n];
                for (int i = 0; i < candidates.size(); i++)
                    for (int j = 0; j < n; j++) data[i][j] = ((HistoryVm)candidates.get(i)).cpuHistory().get(j);
                List<Double> r2 = getCorrelationCoefficients(data);
                int best = -1;
                double max = -1;
                for (int i = 0; i < r2.size(); i++)
                    if (Double.isFinite(r2.get(i)) && r2.get(i) > max) { best = i; max = r2.get(i); }
                if (best >= 0) return candidates.get(best);
            } catch (RuntimeException unavailableRegression) { /* MMT below */ }
            PowerVm best = candidates.get(0);
            for (PowerVm vm : candidates) if (vm.getRam() < best.getRam()) best = vm;
            return best;
        }
    }
}
