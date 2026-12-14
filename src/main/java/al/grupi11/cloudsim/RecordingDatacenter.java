package al.grupi11.cloudsim;

import java.util.*;
import org.cloudbus.cloudsim.*;
import org.cloudbus.cloudsim.core.*;
import org.cloudbus.cloudsim.power.*;
import org.cloudbus.cloudsim.core.predicates.PredicateType;

/** CloudSim telemetry and fixed-horizon endpoint, with optional migration-link scheduling. */
public class RecordingDatacenter extends PowerDatacenter {
    public final List<String> samples = new ArrayList<String>();
    public final List<String> migrations = new ArrayList<String>();
    public final List<String> initialPlacement = new ArrayList<String>();
    public final List<String> resources = new ArrayList<String>();
    public MigrationNetwork network;
    public boolean enforceResources;
    private int expectedInitialCloudlets, submittedInitialCloudlets;
    private boolean initialSubmissionStarted;
    private final Map<Integer,Integer> lastHost = new HashMap<Integer,Integer>();
    public double observationEnd() { return getLastProcessTime(); }
    /** At t=0 no workload has been submitted. This is an observed inactive state,
     * not a backwards extension of the first periodic sample. The harness submits
     * one cloudlet for each supplied VM in its initial batch.
     */
    void initializeMeasurements(List<? extends Vm> vms) {
        if(!enforceResources || CloudSim.clock()!=0 || expectedInitialCloudlets!=0 || vms.isEmpty())
            throw new IllegalStateException("Initialize reserved measurements once before simulation");
        expectedInitialCloudlets=vms.size();
        for(Vm vm:vms) vm.addStateHistoryEntry(0,0,0,false);
        for(PowerHost host:this.<PowerHost>getHostList()) host.addStateHistoryEntry(0,0,0,false);
        recordSnapshot();
    }
    private void synchronizeEnergyStates() {
        if(enforceResources) for(PowerHost host:this.<PowerHost>getHostList())
            ((ReservedPowerHost)host).synchronizeEnergyState();
    }
    /** Align both policies to the same 24-hour endpoint, including the final partial interval. */
    @Override public void shutdownEntity() {
        if (CloudSim.clock() > getLastProcessTime() && CloudSim.clock() <= ExperimentRunner.LIMIT)
            updateCloudetProcessingWithoutSchedulingFutureEventsForce();
        super.shutdownEntity();
    }
    public RecordingDatacenter(String name, DatacenterCharacteristics ch, VmAllocationPolicy p,
            List<Storage> storage, double interval) throws Exception {
        super(name,ch,p,storage,interval);
        samples.add("time_s,energy_kwh,active_hosts,total_requested_mips,total_allocated_mips,migrations");
        migrations.add("time_s,vm_id,source_host,target_host,stage");
        initialPlacement.add("vm_id,host_id");
        resources.add("time_s,host_id,ram_used_mb,ram_capacity_mb,bw_used_kbps,bw_capacity_kbps,vm_count");
    }
    @Override protected void processVmCreate(SimEvent ev, boolean ack) {
        super.processVmCreate(ev,ack);
        Vm vm = (Vm) ev.getData();
        if (vm.getHost()!=null) {
            initialPlacement.add(vm.getId()+","+vm.getHost().getId());
            lastHost.put(vm.getId(),vm.getHost().getId());
        }
        synchronizeEnergyStates();
    }
    @Override protected void processCloudletSubmit(SimEvent ev,boolean ack) {
        if(enforceResources && !initialSubmissionStarted) {
            if(expectedInitialCloudlets==0) throw new IllegalStateException("Measurements not initialized");
            initialSubmissionStarted=true;
            double now=CloudSim.clock(), elapsed=now-getLastProcessTime(), energy=0;
            for(PowerHost host:this.<PowerHost>getHostList()) {
                // All VMs exist, but no cloudlet is submitted yet. Advance empty
                // schedulers without recording a fictitious workload history.
                for(Vm vm:host.getVmList()) vm.getCloudletScheduler().updateVmProcessing(
                        now,host.getVmScheduler().getAllocatedMipsForVm(vm));
                energy+=host.getEnergyLinearInterpolation(0,0,elapsed);
            }
            setPower(getPower()+energy);
            setLastProcessTime(now);
        }
        super.processCloudletSubmit(ev,ack);
        if(enforceResources && submittedInitialCloudlets<expectedInitialCloudlets
                && ++submittedInitialCloudlets==expectedInitialCloudlets) {
            // The complete batch is now actually running. Updating hosts directly
            // records t=0.1 histories without deleting not-yet-submitted VMs or
            // adding another periodic scheduling event.
            for(PowerHost host:this.<PowerHost>getHostList()) host.updateVmsProcessing(CloudSim.clock());
            synchronizeEnergyStates();
            recordSnapshot();
        }
    }
    @Override protected double updateCloudetProcessingWithoutSchedulingFutureEventsForce() {
        double t=super.updateCloudetProcessingWithoutSchedulingFutureEventsForce();
        synchronizeEnergyStates();
        recordSnapshot();
        return t;
    }
    private void recordSnapshot() {
        int active=0;
        double requested=0,allocated=0;
        for (PowerHost host:this.<PowerHost>getHostList()) {
            int ram=host.getRamProvisioner().getUsedRam();
            long bw=host.getBwProvisioner().getUsedBw();
            if(enforceResources && (ram>host.getRam() || bw>host.getBw() || ram<0 || bw<0))
                throw new IllegalStateException("Resource capacity exceeded");
            resources.add(String.format(Locale.US,"%.6f,%d,%d,%d,%d,%d,%d",
                CloudSim.clock(),host.getId(),ram,host.getRam(),bw,host.getBw(),host.getVmList().size()));
            if (host.getUtilizationOfCpu()>0) active++;
            for (Vm vm:host.getVmList()) {
                if (!host.getVmsMigratingIn().contains(vm)) requested+=vm.getCurrentRequestedTotalMips();
                allocated+=host.getTotalAllocatedMipsForVm(vm);
            }
        }
        samples.add(String.format(Locale.US,"%.6f,%.12f,%d,%.6f,%.6f,%d",CloudSim.clock(),
                getPower()/3600000,active,requested,allocated,getMigrationCount()));
    }
    /** Adapted from GPL CloudSim 3.0.3 PowerDatacenter.updateCloudletProcessing.
     * With network==null the original implementation is used unchanged.
     * With a topology, only migration completion delay is replaced by link reservations.
     * Pending transfers retain CloudSim's in-migration CPU penalty while queued.
     */
    @Override protected void updateCloudletProcessing() {
        if(network==null) { super.updateCloudletProcessing(); return; }
        if(getCloudletSubmitted()==-1 || getCloudletSubmitted()==CloudSim.clock()) {
            CloudSim.cancelAll(getId(),new PredicateType(CloudSimTags.VM_DATACENTER_EVENT));
            schedule(getId(),getSchedulingInterval(),CloudSimTags.VM_DATACENTER_EVENT); return;
        }
        double now=CloudSim.clock();
        if(now>getLastProcessTime()) {
            double min=updateCloudetProcessingWithoutSchedulingFutureEventsForce();
            if(!isDisableMigrations()) {
                List<Map<String,Object>> plan=getVmAllocationPolicy().optimizeAllocation(getVmList());
                if(plan!=null) for(Map<String,Object> move:plan) {
                    Vm vm=(Vm)move.get("vm");
                    PowerHost source=(PowerHost)vm.getHost(), target=(PowerHost)move.get("host");
                    double delay=network.reserve(now,vm,source,target);
                    target.addMigratingInVm(vm); incrementMigrationCount();
                    send(getId(),delay,CloudSimTags.VM_MIGRATE,move);
                }
                synchronizeEnergyStates();
            }
            if(min!=Double.MAX_VALUE) {
                CloudSim.cancelAll(getId(),new PredicateType(CloudSimTags.VM_DATACENTER_EVENT));
                send(getId(),getSchedulingInterval(),CloudSimTags.VM_DATACENTER_EVENT);
            }
            setLastProcessTime(now);
        }
    }
    @Override protected void processVmMigrate(SimEvent ev,boolean ack) {
        @SuppressWarnings("unchecked") Map<String,Object> move=(Map<String,Object>)ev.getData();
        Vm vm=(Vm)move.get("vm");
        Host target=(Host)move.get("host");
        int old=lastHost.containsKey(vm.getId())?lastHost.get(vm.getId()):-1;
        super.processVmMigrate(ev,ack);
        if (vm.getHost()==null || vm.getHost().getId()!=target.getId())
            throw new IllegalStateException("Migration failed at "+CloudSim.clock()+" VM "+vm.getId()+" source "+old+" target "+target.getId()+" actual "+(vm.getHost()==null?-1:vm.getHost().getId()));
        migrations.add(String.format(Locale.US,"%.6f,%d,%d,%d,completed",CloudSim.clock(),
                vm.getId(),old,target.getId()));
        lastHost.put(vm.getId(),target.getId());
        synchronizeEnergyStates();
    }
}
