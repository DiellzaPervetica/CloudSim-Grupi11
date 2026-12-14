package al.grupi11.cloudsim;

import java.util.*;
import org.cloudbus.cloudsim.*;
import org.cloudbus.cloudsim.core.CloudSim;
import org.cloudbus.cloudsim.examples.power.Helper;
import org.cloudbus.cloudsim.power.*;

/** Analytic energy cases and a real CloudSim submission/endpoint regression. */
public final class MeasurementTests {
    private static int passed;
    private static void check(String label,boolean condition) {
        if(!condition) throw new AssertionError(label);
        passed++;
        System.out.println("PASS: "+label);
    }
    private static boolean near(double a,double b) { return Math.abs(a-b)<1e-7; }

    public static void run() throws Exception {
        passed=0;
        CloudSim.init(1,Calendar.getInstance(),false);
        Log.disable();
        ReservedPowerHost host=(ReservedPowerHost)ExperimentRunner.reservedHosts(1).get(0);
        check("empty host consumes no energy",host.getEnergyLinearInterpolation(0,0,10)==0);
        HistoryVm vm=new HistoryVm(99,1,1000,500,true);
        host.vmCreate(vm);
        host.synchronizeEnergyState();
        check("occupied idle G4 interval equals 86 W times duration",near(host.getEnergyLinearInterpolation(0,0,10),860));
        check("SPECpower G4 20-to-80 percent trapezoid is 1023 J",near(host.getEnergyLinearInterpolation(.2,.8,10),1023));
        int rows=host.energyIntervals().size();
        check("zero-duration measurement has no energy or interval row",host.getEnergyLinearInterpolation(.8,.8,0)==0 && host.energyIntervals().size()==rows);
        host.vmDestroy(vm);
        host.synchronizeEnergyState();
        check("host switched off at event consumes zero next interval",host.getEnergyLinearInterpolation(0,0,10)==0);

        CloudSim.init(1,Calendar.getInstance(),false);
        DatacenterBroker broker=Helper.createBroker();
        List<PowerHost> hosts=ExperimentRunner.reservedHosts(1);
        vm=new HistoryVm(0,broker.getId(),1000,500,true);
        List<Vm> vms=Arrays.<Vm>asList(vm);
        RecordingDatacenter dc=(RecordingDatacenter)Helper.createDatacenter("measurement-test",
                RecordingDatacenter.class,hosts,new IqrMcNoDuplicatePolicy(hosts));
        dc.enforceResources=true;
        dc.network=new MigrationNetwork(1,10000000);
        dc.setDisableMigrations(true);
        dc.initializeMeasurements(vms);
        Cloudlet cl=new Cloudlet(0,216000000,1,300,300,new UtilizationModelFull(),
                new UtilizationModelNull(),new UtilizationModelNull());
        cl.setUserId(broker.getId()); cl.setVmId(0);
        broker.submitVmList(vms); broker.submitCloudletList(Arrays.asList(cl));
        CloudSim.terminateSimulation(ExperimentRunner.LIMIT);
        CloudSim.startSimulation(); CloudSim.stopSimulation();
        ExperimentRunner.Metrics.requireFullCoverage(vms,hosts,dc.observationEnd());
        List<VmStateHistoryEntry> history=vm.getStateHistory();
        check("VM history starts with actual zero-demand pre-submission state",
                history.get(0).getTime()==0 && history.get(0).getRequestedMips()==0 && history.get(0).getAllocatedMips()==0);
        VmStateHistoryEntry submitted=history.get(1);
        check("VM demand recorded at actual submission before first periodic tick",
                near(submitted.getTime(),.1) && near(submitted.getRequestedMips(),1000) && near(submitted.getAllocatedMips(),1000));
        check("all VMs survive initialization and reach measurement endpoint",
                dc.initialPlacement.size()==2 && history.get(history.size()-1).getTime()==ExperimentRunner.LIMIT);
        ExperimentRunner.Metrics metrics=ExperimentRunner.Metrics.compute(vms,hosts,ExperimentRunner.LIMIT);
        check("active-host integral includes first five minutes",near(metrics.activeHostSeconds,ExperimentRunner.LIMIT-.1));
        check("constant fully served workload has zero SLA deficit",near(metrics.overall,0) && near(metrics.slatah,0));
        // Independent interpolation of the published G4 SPECpower points 20%=92.6 W,
        // 30%=96 W; this VM's CPU fraction is 1000/3720 throughout its execution.
        double power=92.6+(1000.0/3720-.2)/.1*(96-92.6);
        double expected=86*.1+power*(ExperimentRunner.LIMIT-.1);
        check("full-run energy includes idle pre-submission and initial CPU interval",near(dc.getPower(),expected));
        List<String> intervals=((ReservedPowerHost)hosts.get(0)).energyIntervals();
        double cursor=0,sum=0;
        for(String row:intervals) {
            String[] r=row.split(",");
            double start=Double.parseDouble(r[1]),end=Double.parseDouble(r[2]);
            if(!near(start,cursor) || end<=start) throw new AssertionError("energy interval coverage");
            cursor=end; sum+=Double.parseDouble(r[7]);
        }
        check("energy intervals cover zero to endpoint with matching joules",near(cursor,ExperimentRunner.LIMIT) && near(sum,dc.getPower()));
        System.out.println("PASS: "+passed+" measurement/energy checks");
    }
}
