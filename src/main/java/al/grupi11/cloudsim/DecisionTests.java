package al.grupi11.cloudsim;

import java.util.*;
import org.cloudbus.cloudsim.*;
import org.cloudbus.cloudsim.core.CloudSim;
import org.cloudbus.cloudsim.examples.power.Helper;
import org.cloudbus.cloudsim.power.*;

/** Deterministic tests of real planner branches, not copies of the implementation. */
public final class DecisionTests {
    private static int passed;
    static void check(String label,boolean result) {
        if(!result) throw new AssertionError(label);
        passed++; System.out.println("PASS: "+label);
    }
    static final class DemandVm extends HistoryVm {
        double fraction;
        DemandVm(int id,double mips,int ram,double fraction) {
            super(id,1,mips,ram,true); this.fraction=fraction; setBeingInstantiated(false);
        }
        @Override public List<Double> getCurrentRequestedMips() { return Arrays.asList(getMips()*fraction); }
    }
    static final class Probe extends AdaptiveEnergyAwarePolicy {
        Probe(List<PowerHost> hosts,AdaptiveConfig c) { super(hosts,c); setPlanning(true); }
        List<Map<String,Object>> pack(List<Vm> vms,Set<Host> excluded) {
            return getNewVmPlacementFromUnderUtilizedHost(vms,excluded);
        }
    }
    static Set<Host> exclude(Host h) { return new HashSet<Host>(Arrays.asList(h)); }
    static AdaptiveConfig config(double horizon) { return new AdaptiveConfig(900,false,.2,.05,horizon,.4,10000000); }
    public static void run() {
        passed=0;
        CloudSim.init(1,Calendar.getInstance(),false); Log.disable();
        List<PowerHost> hosts=ExperimentRunner.reservedHosts(2);
        Probe policy=new Probe(hosts,config(1800));
        DemandVm filler=new DemandVm(1,1000,3000,.1), candidate=new DemandVm(2,1000,2000,.1);
        check("fixture RAM allocation",hosts.get(1).vmCreate(filler));
        int before=hosts.get(1).getRamProvisioner().getUsedRam();
        check("destination rejected when reserved RAM is insufficient",policy.findHostForVm(candidate,exclude(hosts.get(0)))==null);
        check("failed lookup leaves target RAM unchanged",before==hosts.get(1).getRamProvisioner().getUsedRam());
        check("full RAM and BW remain requested after instantiation",candidate.getCurrentRequestedRam()==2000 && candidate.getCurrentRequestedBw()==100000);
        hosts=ExperimentRunner.reservedHosts(2); policy=new Probe(hosts,config(1800));
        DemandVm busy=new DemandVm(3,2500,500,1), incoming=new DemandVm(4,2500,500,1);
        hosts.get(1).vmCreate(busy);
        check("destination rejected when projected CPU exceeds threshold",policy.findHostForVm(incoming,exclude(hosts.get(0)))==null);
        hosts=ExperimentRunner.reservedHosts(2); policy=new Probe(hosts,config(1800));
        DemandVm a=new DemandVm(5,2000,1000,.5), b=new DemandVm(6,2000,1000,.5);
        hosts.get(0).vmCreate(a); hosts.get(0).vmCreate(b); policy.recordMigration(a); policy.recordMigration(b);
        check("cooldown blocks a nonemergency selection",policy.selectVm(hosts.get(0))==null);
        a.fraction=b.fraction=1;
        check("CPU emergency above 100 percent overrides cooldown",policy.selectVm(hosts.get(0))!=null);
        hosts=ExperimentRunner.reservedHosts(2); policy=new Probe(hosts,config(1800));
        DemandVm resident=new DemandVm(7,1000,2000,.1);
        hosts.get(1).vmCreate(resident);
        a=new DemandVm(8,1000,1100,.1); b=new DemandVm(9,1000,1100,.1);
        hosts.get(0).vmCreate(a); hosts.get(0).vmCreate(b);
        policy.setSource(a,hosts.get(0)); policy.setSource(b,hosts.get(0));
        before=hosts.get(1).getRamProvisioner().getUsedRam();
        List<Map<String,Object>> plan=policy.pack(Arrays.<Vm>asList(a,b),exclude(hosts.get(0)));
        check("partial consolidation is cancelled when the second VM cannot fit",plan.isEmpty());
        check("partial consolidation rollback restores target reservations",before==hosts.get(1).getRamProvisioner().getUsedRam() && hosts.get(1).getVmList().size()==1);
        hosts=ExperimentRunner.reservedHosts(2); policy=new Probe(hosts,config(0));
        resident=new DemandVm(10,1000,500,.1); a=new DemandVm(11,1000,500,.1);
        hosts.get(1).vmCreate(resident); hosts.get(0).vmCreate(a); policy.setSource(a,hosts.get(0));
        plan=policy.pack(Arrays.<Vm>asList(a),exclude(hosts.get(0)));
        check("zero payback horizon rejects an otherwise feasible consolidation",plan.isEmpty());
        check("payback rejection releases target RAM",hosts.get(1).getRamProvisioner().getUsedRam()==500);
        hosts=ExperimentRunner.reservedHosts(2); policy=new Probe(hosts,config(1800));
        a=new DemandVm(12,1000,500,.1); b=new DemandVm(13,1000,500,.1);
        policy.allocateHostForVm(a,hosts.get(0)); policy.allocateHostForVm(b,hosts.get(1));
        for(PowerHost fixture:hosts) fixture.updateVmsProcessing(0);
        check("first low-load observation does not consolidate",policy.optimizeAllocation(Arrays.<Vm>asList(a,b)).isEmpty());
        plan=policy.optimizeAllocation(Arrays.<Vm>asList(a,b));
        check("second low-load observation allows consolidation",plan.size()==1);
        check("planner restores source allocation after proposing a migration",a.getHost()==hosts.get(0) && b.getHost()==hosts.get(1));
        MigrationNetwork net=new MigrationNetwork(2,50000);
        double end1=net.reserve(0,a,hosts.get(0),hosts.get(1));
        double end2=net.reserve(0,b,hosts.get(1),hosts.get(0));
        check("shared migration links serialize transfers",Math.abs(end2-2*end1)<1e-8);
        check("cross-rack bandwidth caps transfer duration",Math.abs(end1-(500*8000.0/50000+.001))<1e-8);
        bandwidthAwareMigrationRegression();
        hosts=ExperimentRunner.reservedHosts(2); PowerHost h=hosts.get(0);
        ((ReservedPowerHost)h).synchronizeEnergyState();
        check("empty powered-off host consumes zero energy",h.getEnergyLinearInterpolation(0,0,300)==0);
        a=new DemandVm(14,1000,500,0); h.vmCreate(a);
        // Actual creation commits the on state before the following energy interval.
        ((ReservedPowerHost)h).synchronizeEnergyState();
        check("host retaining an idle VM consumes idle power",Math.abs(h.getEnergyLinearInterpolation(0,0,300)-h.getPowerModel().getPower(0)*300)<1e-8);
        idleHostAndPlacementRegressions();
        System.out.println("PASS: "+passed+" decision/resource/network checks");
    }

    private static void idleHostAndPlacementRegressions() {
        AdaptiveConfig energyOnly=new AdaptiveConfig(0,false,0,0,1800,.4,10000000);
        List<PowerHost> hosts=ExperimentRunner.reservedHosts(3);
        Probe policy=new Probe(hosts,energyOnly);
        DemandVm idle=new DemandVm(101,1000,500,0), busy=new DemandVm(102,1000,500,.1);
        policy.allocateHostForVm(idle,hosts.get(0)); policy.allocateHostForVm(busy,hosts.get(1));
        for(PowerHost host:hosts) host.updateVmsProcessing(0);
        check("adaptive keeps occupied zero-CPU host on",!policy.getSwitchedOffHosts().contains(hosts.get(0)));
        check("adaptive classifies empty reserved host off",policy.getSwitchedOffHosts().contains(hosts.get(2)));
        check("idle consolidation still requires two low-load observations",policy.optimizeAllocation(Arrays.<Vm>asList(idle,busy)).isEmpty());
        List<Map<String,Object>> plan=policy.optimizeAllocation(Arrays.<Vm>asList(idle,busy));
        check("adaptive consolidates zero-CPU source into occupied host",plan.size()==1
                && plan.get(0).get("vm")==idle && plan.get(0).get("host")==hosts.get(1));

        hosts=ExperimentRunner.reservedHosts(3); policy=new Probe(hosts,energyOnly);
        idle=new DemandVm(103,1000,500,0); DemandVm idleTarget=new DemandVm(104,1000,500,0);
        policy.allocateHostForVm(idle,hosts.get(0)); policy.allocateHostForVm(idleTarget,hosts.get(1));
        for(PowerHost host:hosts) host.updateVmsProcessing(0);
        policy.optimizeAllocation(Arrays.<Vm>asList(idle,idleTarget));
        plan=policy.optimizeAllocation(Arrays.<Vm>asList(idle,idleTarget));
        check("adaptive can consolidate into occupied zero-CPU target",plan.size()==1
                && plan.get(0).get("vm")==idle && plan.get(0).get("host")==hosts.get(1));
        check("idle planning restores both source and target allocation",idle.getHost()==hosts.get(0)
                && idleTarget.getHost()==hosts.get(1) && hosts.get(0).getVmList().size()==1
                && hosts.get(1).getVmList().size()==1);

        hosts=ExperimentRunner.reservedHosts(3);
        IqrMcNoDuplicatePolicy baseline=new IqrMcNoDuplicatePolicy(hosts);
        idle=new DemandVm(105,1000,500,0); idleTarget=new DemandVm(106,1000,500,0);
        baseline.allocateHostForVm(idle,hosts.get(0)); baseline.allocateHostForVm(idleTarget,hosts.get(1));
        for(PowerHost host:hosts) host.updateVmsProcessing(0);
        check("baseline keeps occupied idle hosts on and empty hosts off",
                baseline.getSwitchedOffHosts().equals(Arrays.asList(hosts.get(2))));
        plan=baseline.optimizeAllocation(Arrays.<Vm>asList(idle,idleTarget));
        check("baseline consolidates idle source into idle target",plan.size()==1
                && plan.get(0).get("vm")==idle && plan.get(0).get("host")==hosts.get(1));
        hosts.get(1).addMigratingInVm(idle);
        check("baseline never evacuates a reserved host receiving a migration",
                baseline.getUnderUtilizedHost(exclude(hosts.get(0)))==null);

        hosts=Helper.createHostList(2); policy=new Probe(hosts,energyOnly);
        idle=new DemandVm(107,1000,500,0); policy.allocateHostForVm(idle,hosts.get(0));
        for(PowerHost host:hosts) host.updateVmsProcessing(0);
        baseline=new IqrMcNoDuplicatePolicy(hosts);
        check("legacy policies retain CPU-zero off semantics",policy.getSwitchedOffHosts().contains(hosts.get(0))
                && baseline.getSwitchedOffHosts().contains(hosts.get(0)));

        hosts=ExperimentRunner.reservedHosts(3); policy=new Probe(hosts,energyOnly);
        PowerHost preferred=hosts.get(0), alternative=hosts.get(2);
        double capacity=preferred.getTotalMips();
        preferred.vmCreate(new DemandVm(108,capacity*.3,200,1));
        preferred.vmCreate(new DemandVm(109,capacity*.3,200,1));
        alternative.vmCreate(new DemandVm(110,capacity*.1,200,1));
        preferred.updateVmsProcessing(0); alternative.updateVmsProcessing(0);
        // An earlier tentative placement changes the scheduler, not the frozen host CPU sample.
        preferred.vmCreate(new DemandVm(111,capacity*.049,200,1));
        DemandVm incoming=new DemandVm(112,capacity*.049,200,1);
        check("placement uses marginal power after earlier tentative allocation",
                policy.findHostForVm(incoming,exclude(hosts.get(1)))==preferred);

        hosts=ExperimentRunner.reservedHosts(3); policy=new Probe(hosts,energyOnly);
        PowerHost empty=hosts.get(0), occupied=hosts.get(2);
        DemandVm removed=new DemandVm(113,capacity*.3,200,1);
        empty.vmCreate(removed); empty.updateVmsProcessing(0); empty.vmDestroy(removed);
        occupied.vmCreate(new DemandVm(114,capacity*.1,200,1)); occupied.updateVmsProcessing(0);
        check("placement includes idle activation cost for empty host",
                policy.findHostForVm(incoming,exclude(hosts.get(1)))==occupied);
    }

    private static void bandwidthAwareMigrationRegression() {
        List<PowerHost> hosts=ExperimentRunner.reservedHosts(2);
        PowerHost source=hosts.get(0),target=hosts.get(1);
        DemandVm moving=new DemandVm(201,1000,500,.1);
        if(!source.vmCreate(moving)) throw new AssertionError("source fixture allocation");
        for(int i=0;i<6;i++) if(!source.vmCreate(new DemandVm(202+i,1000,500,.1)))
            throw new AssertionError("source reservation fixture allocation");
        for(int i=0;i<5;i++) if(!target.vmCreate(new DemandVm(208+i,1000,500,.1)))
            throw new AssertionError("target reservation fixture allocation");
        double sourceRate=MigrationNetwork.rateKbps(moving,source,target,500000,2);
        check("migration rate protects other source BW reservations",Math.abs(sourceRate-400000)<1e-8);
        AdaptiveConfig c=new AdaptiveConfig(0,false,0,0,1800,.4,500000);
        Probe policy=new Probe(hosts,c);
        policy.setSource(moving,source);
        check("placement estimate uses the shared reservation rate",
                Math.abs(policy.expectedMigrationSeconds(moving,target)-10)<1e-8);
        double endpointPower=source.getMaxPower()+target.getMaxPower();
        check("migration energy sums both heterogeneous host power bounds",
                Math.abs(policy.estimatedMigrationEnergy(moving,target)-endpointPower*10)<1e-8);
        MigrationNetwork network=new MigrationNetwork(2,500000);
        double duration=network.reserve(0,moving,source,target);
        check("reserved transfer duration follows measured endpoint headroom",
                Math.abs(duration-(500*8000.0/400000+.001))<1e-8);
        String[] columns=network.reservations.get(1).split(",");
        check("network export records both BW snapshots and VM reservation",
                columns.length==13 && columns[7].equals("700000") && columns[8].equals("500000")
                        && columns[9].equals("100000") && columns[10].equals("1000000")
                        && columns[11].equals("1000000"));
        source.vmDestroy(moving);
        if(!target.vmCreate(moving)) throw new AssertionError("tentative target fixture allocation");
        check("tentative destination placement is not charged twice against BW",
                Math.abs(MigrationNetwork.rateKbps(moving,source,target,500000,2)-sourceRate)<1e-8);
        check("migration estimate remains stable after tentative reallocation",
                Math.abs(policy.expectedMigrationSeconds(moving,target)-10)<1e-8);

        hosts=ExperimentRunner.reservedHosts(2); source=hosts.get(0);target=hosts.get(1);
        moving=new DemandVm(220,1000,500,.1);
        if(!source.vmCreate(moving)) throw new AssertionError("target pressure source fixture");
        for(int i=0;i<9;i++) if(!target.vmCreate(new DemandVm(221+i,1000,250,.1)))
            throw new AssertionError("target pressure fixture allocation");
        check("migration rate respects free target BW",Math.abs(
                MigrationNetwork.rateKbps(moving,source,target,500000,2)-100000)<1e-8);
    }
}
