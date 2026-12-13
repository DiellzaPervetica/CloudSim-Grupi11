package al.grupi11.cloudsim;

import java.util.*;
import org.cloudbus.cloudsim.Vm;
import org.cloudbus.cloudsim.power.PowerHost;

/** Two-rack circuit reservation abstraction (not a packet/pre-copy simulator).
 * Each link carries one migration at a time. Disjoint paths may run concurrently.
 * A migration reserves source/target uplinks and both ToRs, plus the core if crossing racks.
 */
public final class MigrationNetwork {
    public final double coreKbps;
    private final int split;
    private final Map<String,Double> available = new HashMap<String,Double>();
    public final List<String> reservations = new ArrayList<String>();
    public MigrationNetwork(int hosts,double coreKbps) {
        if(coreKbps<=0) throw new IllegalArgumentException("core bandwidth");
        this.coreKbps=coreKbps; split=(hosts+1)/2;
        reservations.add("vm_id,source_host,target_host,requested_s,start_s,end_s,rate_kbps,links");
    }
    int rack(int host) { return host<split ? 0 : 1; }
    public double reserve(double now,Vm vm,PowerHost source,PowerHost target) {
        List<String> links=new ArrayList<String>();
        links.add("host"+source.getId()); links.add("host"+target.getId());
        int a=rack(source.getId()), b=rack(target.getId());
        links.add("rack"+a);
        if(a!=b) { links.add("rack"+b); links.add("core"); }
        double rate=Math.min(source.getBw()/2.0,target.getBw()/2.0);
        rate=Math.min(rate,10000000); // ToR fabric: 10 Gbit/s
        if(a!=b) rate=Math.min(rate,coreKbps);
        double start=now;
        for(String link:links) if(available.containsKey(link)) start=Math.max(start,available.get(link));
        double end=start+vm.getRam()*8000.0/rate+0.001;
        for(String link:links) available.put(link,end);
        reservations.add(String.format(Locale.US,"%d,%d,%d,%.6f,%.6f,%.6f,%.3f,%s",
            vm.getId(),source.getId(),target.getId(),now,start,end,rate,String.join(";",links)));
        return end-now;
    }
}
