package al.grupi11.cloudsim;

import java.util.*;
import org.cloudbus.cloudsim.*;
import org.cloudbus.cloudsim.examples.power.Helper;
import org.cloudbus.cloudsim.power.PowerHost;

/** Small numerical tests independent of a full experimental run. */
public final class SelfTest {
    private static void near(String label,double actual,double expected) {
        if(!Double.isFinite(actual) || !Double.isFinite(expected) || Math.abs(actual-expected)>1e-10)
            throw new AssertionError(label+": "+actual+" != "+expected);
    }
    public static void main(String[] args) throws Exception {
        near("forecast constant",AdaptiveEnergyAwarePolicy.forecast(0.3,Arrays.asList(0.3,0.3,0.3)),0.3);
        near("forecast current spike",AdaptiveEnergyAwarePolicy.forecast(0.9,Arrays.asList(0.2,0.2)),0.9);
        near("forecast rising",AdaptiveEnergyAwarePolicy.forecast(0.2,Arrays.asList(0.6,0.2)),0.56);
        near("forecast bound",AdaptiveEnergyAwarePolicy.forecast(1,Arrays.asList(1.0,0.0)),1);
        HistoryVm vm=new HistoryVm(0,0,1000,1000);
        vm.getStateHistory().add(new VmStateHistoryEntry(0,100,100,false));
        vm.getStateHistory().add(new VmStateHistoryEntry(10,80,100,true));
        vm.getStateHistory().add(new VmStateHistoryEntry(15,100,100,false));
        List<PowerHost> hosts=Helper.createHostList(1);
        PowerHost host=hosts.get(0);
        host.getStateHistory().add(new HostStateHistoryEntry(0,100,100,true));
        host.getStateHistory().add(new HostStateHistoryEntry(10,80,100,true));
        host.getStateHistory().add(new HostStateHistoryEntry(15,100,100,true));
        ExperimentRunner.Metrics m=ExperimentRunner.Metrics.compute(Arrays.<Vm>asList(vm),hosts,20);
        near("overall time-weighted deficit",m.overall,0.05);
        near("PDM time-weighted deficit",m.pdm,0.05);
        near("SLATAH active time",m.slatah,0.25);
        near("mean active hosts",m.activeHostSeconds/20,1);
        near("migration bandwidth units",AdaptiveEnergyAwarePolicy.migrationSeconds(vm,host),16);
        System.out.println("PASS: 9 numerical checks (forecast, metrics, endpoint, migration units)");
        DecisionTests.run();
        MeasurementTests.run();
    }
}
