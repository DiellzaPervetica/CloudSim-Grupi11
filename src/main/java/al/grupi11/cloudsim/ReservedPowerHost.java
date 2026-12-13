package al.grupi11.cloudsim;

import java.util.*;
import org.cloudbus.cloudsim.*;
import org.cloudbus.cloudsim.power.*;
import org.cloudbus.cloudsim.power.models.PowerModel;
import org.cloudbus.cloudsim.provisioners.*;

/** Keep zero-CPU VMs alive until their cloudlets finish; retain full RAM/BW reservations. */
public final class ReservedPowerHost extends PowerHostUtilizationHistory {
    private boolean previousOn, firstEnergy=true;
    public ReservedPowerHost(int id,RamProvisioner ram,BwProvisioner bw,long storage,List<Pe> pes,
            VmScheduler scheduler,PowerModel power) {
        super(id,ram,bw,storage,pes,scheduler,power);
    }
    @Override public List<Vm> getCompletedVms() {
        List<Vm> done=new ArrayList<Vm>();
        for(Vm vm:getVmList()) if(!vm.isInMigration() && !vm.isBeingInstantiated()
                && vm.getCloudletScheduler().runningCloudlets()==0) done.add(vm);
        return done;
    }
    /** A host retaining a VM consumes idle power even at zero CPU demand.
     * Empty hosts are off. State changes use trapezoidal integration; boot time is omitted.
     * This hook is called only by real datacenter updates, never by the placement planner.
     */
    @Override public double getEnergyLinearInterpolation(double from,double to,double seconds) {
        boolean on=!getVmList().isEmpty();
        if(firstEnergy) { previousOn=on; firstEnergy=false; }
        double p0=previousOn ? getPowerModel().getPower(Math.max(0,Math.min(1,from))) : 0;
        double p1=on ? getPowerModel().getPower(Math.max(0,Math.min(1,to))) : 0;
        previousOn=on;
        return (p0+p1)*.5*seconds;
    }
}
