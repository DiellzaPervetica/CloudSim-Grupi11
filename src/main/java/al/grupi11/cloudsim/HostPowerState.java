package al.grupi11.cloudsim;

import java.util.*;
import org.cloudbus.cloudsim.Host;
import org.cloudbus.cloudsim.power.PowerHost;

/** Keep planner off-state semantics consistent with the selected host energy model. */
final class HostPowerState {
    private HostPowerState() { }

    static boolean isOff(PowerHost host) {
        return host instanceof ReservedPowerHost
                ? host.getVmList().isEmpty() : host.getUtilizationOfCpu() == 0;
    }

    static List<PowerHost> switchedOff(List<? extends Host> hosts) {
        List<PowerHost> result = new ArrayList<PowerHost>();
        for (Host host : hosts) if (isOff((PowerHost)host)) result.add((PowerHost)host);
        return result;
    }
}
