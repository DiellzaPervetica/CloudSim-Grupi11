package al.grupi11.cloudsim;

import java.util.*;
import org.cloudbus.cloudsim.CloudletSchedulerDynamicWorkload;
import org.cloudbus.cloudsim.power.PowerVm;

/** Existing CPU history plus optional constant nominal RAM/BW reservation. */
public class HistoryVm extends PowerVm {
    private final boolean reserveResources;
    public HistoryVm(int id, int brokerId, double mips, int ram) {
        this(id,brokerId,mips,ram,false);
    }
    public HistoryVm(int id, int brokerId, double mips, int ram, boolean reserved) {
        super(id,brokerId,mips,1,ram,100000,2500,1,"Xen",
            new CloudletSchedulerDynamicWorkload(mips,1),300);
        reserveResources=reserved;
    }
    @Override public int getCurrentRequestedRam() {
        return reserveResources ? getRam() : super.getCurrentRequestedRam();
    }
    @Override public long getCurrentRequestedBw() {
        return reserveResources ? getBw() : super.getCurrentRequestedBw();
    }
    public List<Double> cpuHistory() { return Collections.unmodifiableList(getUtilizationHistory()); }
}
