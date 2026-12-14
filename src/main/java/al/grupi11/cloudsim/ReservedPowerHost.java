package al.grupi11.cloudsim;

import java.util.*;
import org.cloudbus.cloudsim.*;
import org.cloudbus.cloudsim.core.CloudSim;
import org.cloudbus.cloudsim.power.*;
import org.cloudbus.cloudsim.power.models.PowerModel;
import org.cloudbus.cloudsim.provisioners.*;

/** Keep zero-CPU VMs alive until their cloudlets finish; retain full RAM/BW reservations. */
public final class ReservedPowerHost extends PowerHostUtilizationHistory {
    private boolean previousOn, firstEnergy=true;
    private final List<String> energyIntervals = new ArrayList<String>();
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
    /** Commit actual occupancy after an event, never during tentative placement. */
    void synchronizeEnergyState() {
        previousOn=!getVmList().isEmpty();
        firstEnergy=false;
    }
    List<String> energyIntervals() { return Collections.unmodifiableList(energyIntervals); }

    /** Occupied idle hosts consume power. CPU power is integrated by the trapezoid rule;
     * occupancy changes take effect at their event time (boot time/energy are omitted).
     * Zero-duration calls neither consume energy nor overwrite the committed boundary.
     * The datacenter explicitly synchronizes occupancy after real mutations.
     */
    @Override public double getEnergyLinearInterpolation(double from,double to,double seconds) {
        if(!Double.isFinite(seconds) || seconds<0) throw new IllegalArgumentException("energy interval");
        if(seconds==0) return 0;
        boolean on=!getVmList().isEmpty();
        if(firstEnergy) { previousOn=on; firstEnergy=false; }
        double fromUtil=Math.max(0,Math.min(1,from)), toUtil=Math.max(0,Math.min(1,to));
        double p0=previousOn ? getPowerModel().getPower(fromUtil) : 0;
        double p1=on ? getPowerModel().getPower(toUtil) : 0;
        double energy=(p0+p1)*.5*seconds;
        energyIntervals.add(String.format(Locale.US,"%d,%.9f,%.9f,%.12f,%.12f,%s,%s,%.12f,%s",
                getId(),CloudSim.clock()-seconds,CloudSim.clock(),fromUtil,toUtil,previousOn,on,
                energy,getPowerModel().getClass().getSimpleName()));
        previousOn=on;
        return energy;
    }
}
