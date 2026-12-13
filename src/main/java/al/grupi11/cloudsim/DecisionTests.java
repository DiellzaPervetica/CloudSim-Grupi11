package al.grupi11.cloudsim;

import java.util.*;
import org.cloudbus.cloudsim.*;
import org.cloudbus.cloudsim.core.CloudSim;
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
        hosts=ExperimentRunner.reservedHosts(2); PowerHost h=hosts.get(0);
        check("empty powered-off host consumes zero energy",h.getEnergyLinearInterpolation(0,0,300)==0);
        a=new DemandVm(14,1000,500,0); h.vmCreate(a);
        // First occupied interval is a trapezoidal off-to-idle transition.
        h.getEnergyLinearInterpolation(0,0,300);
        check("host retaining an idle VM consumes idle power",Math.abs(h.getEnergyLinearInterpolation(0,0,300)-h.getPowerModel().getPower(0)*300)<1e-8);
        System.out.println("PASS: "+passed+" decision/resource/network checks");
    }
}
