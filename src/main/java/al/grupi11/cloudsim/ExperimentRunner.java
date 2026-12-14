package al.grupi11.cloudsim;

import java.io.*;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import org.cloudbus.cloudsim.*;
import org.cloudbus.cloudsim.core.CloudSim;
import org.cloudbus.cloudsim.examples.power.Constants;
import org.cloudbus.cloudsim.examples.power.Helper;
import org.cloudbus.cloudsim.power.*;
import org.cloudbus.cloudsim.provisioners.*;

/** Reproducible PlanetLab harness around the original IqrMc configuration. */
public final class ExperimentRunner {
    public static final double LIMIT = 86400;
    public static void main(String[] args) throws Exception {
        Locale.setDefault(Locale.US);
        String mode = args.length > 0 ? args[0] : "demo";
        Path root = Paths.get("").toAbsolutePath();
        Files.createDirectories(root.resolve("results"));
        PrintWriter progress = new PrintWriter(new FileOutputStream(FileDescriptor.out), true);
        if (mode.equals("enhanced")) {
            EnhancedExperiments.run(root,progress);
        } else if(mode.equals("network-check")) {
            AdaptiveConfig selected=EnhancedExperiments.locked(root);
            AdaptiveConfig slow=EnhancedExperiments.cfg(selected.cooldown,selected.riskWeight,1800,.4,true,50000);
            for(int seed:new int[]{11,22,33,44,55}) for(String p:new String[]{"iqrmc_safe","adaptive"})
                run(root,"20110303",seed,120,80,p,"enh_network_50m",progress,true,50000,slow);
        } else if (mode.equals("suite")) {
            for (String day : new String[]{"20110303", "20110306", "20110309"})
                for (int seed : new int[]{11, 22, 33, 44, 55})
                    for (String policy : new String[]{"iqrmc", "adaptive"})
                        run(root, day, seed, 120, 80, policy, 900, true, "main", progress);
        } else if (mode.equals("sensitivity")) {
            for (int seed : new int[]{11, 22, 33, 44, 55}) {
                run(root, "20110303", seed, 120, 80, "adaptive", 0, true, "cooldown0", progress);
                run(root, "20110303", seed, 120, 80, "adaptive", 1800, true, "cooldown1800", progress);
                run(root, "20110303", seed, 120, 80, "adaptive", 900, false, "noPrediction", progress);
            }
        } else if (mode.equals("original")) {
            run(root, "20110303", 0, 0, 800, "iqrmc", 900, true, "original", progress);
            run(root, "20110303", 0, 0, 800, "adaptive", 900, true, "original", progress);
        } else if (mode.equals("sanity")) {
            for (String day : new String[]{"20110303", "20110306", "20110309"})
                for (int seed : new int[]{11, 22, 33, 44, 55})
                    run(root, day, seed, 120, 80, "iqrmc_safe", 900, true, "sanity", progress);
            run(root, "20110303", 0, 0, 800, "iqrmc_safe", 900, true, "sanity_scale", progress);
        } else if (mode.equals("single") || mode.equals("reserved-single")) {
            if (args.length != 7) throw new IllegalArgumentException("single DAY SEED VMS HOSTS POLICY COOLDOWN");
            if(mode.equals("reserved-single"))
                run(root,args[1],Integer.parseInt(args[2]),Integer.parseInt(args[3]),Integer.parseInt(args[4]),
                    args[5],"custom_reserved",progress,true,10000000,EnhancedExperiments.locked(root));
            else run(root, args[1], Integer.parseInt(args[2]), Integer.parseInt(args[3]),
                    Integer.parseInt(args[4]), args[5], Double.parseDouble(args[6]), true, "custom", progress);
        } else if (mode.equals("demo")) {
            AdaptiveConfig selected=EnhancedExperiments.locked(root);
            for(String p:new String[]{"iqrmc_safe","adaptive"})
                run(root,"20110303",11,120,80,p,"custom_reserved",progress,true,10000000,selected);
        } else if (mode.equals("legacy-demo")) {
            run(root, "20110303", 11, 120, 80, "iqrmc", 900, true, "main", progress);
            run(root, "20110303", 11, 120, 80, "adaptive", 900, true, "main", progress);
        } else throw new IllegalArgumentException("Modes: demo, suite, sensitivity, original, sanity, single, enhanced");
        progress.println("Completed. CSV, logs and manifests: " + root.resolve("results"));
    }

    private static void run(Path root, String day, int seed, int count, int hostsCount,
            String name, double cooldown, boolean prediction, String group, PrintWriter progress) throws Exception {
        run(root,day,seed,count,hostsCount,name,group,progress,false,0,new AdaptiveConfig(cooldown,prediction));
    }
    static void run(Path root, String day, int seed, int count, int hostsCount,
            String name, String group, PrintWriter progress, boolean reserved, double networkKbps,
            AdaptiveConfig config) throws Exception {
        double cooldown=config.cooldown; boolean prediction=config.prediction;
        if (!name.equals("iqrmc") && !name.equals("adaptive") && !name.equals("iqrmc_safe"))
            throw new IllegalArgumentException("Unknown policy");
        File[] files = root.resolve("workload/" + day).toFile().listFiles();
        if (files == null) throw new FileNotFoundException("Missing workload/" + day);
        Arrays.sort(files, Comparator.comparing(File::getName));
        List<File> workload = new ArrayList<File>();
        for (File file : files) if (file.isFile()) workload.add(file);
        if (count > 0) {
            if (count > workload.size()) throw new IllegalArgumentException("Too many VMs");
            Collections.shuffle(workload, new Random(seed));
            workload = new ArrayList<File>(workload.subList(0, count));
        }
        int n = workload.size();
        String id = group + "_" + day + "_s" + seed + "_" + name;
        Path out = root.resolve("results/" + id);
        Files.createDirectories(out);
        progress.println("RUN " + id + " (" + n + " VMs, " + hostsCount + " hosts)");
        PrintStream console = System.out;
        PrintStream log = new PrintStream(out.resolve("simulation.log").toFile(), "UTF-8");
        System.setOut(log);
        try {
            Log.setOutput(log);
            Log.disable();
            CloudSim.init(1, new GregorianCalendar(2011, Calendar.MARCH, 3), false);
            DatacenterBroker broker = Helper.createBroker();
            List<PowerHost> hosts = reserved ? reservedHosts(hostsCount) : Helper.createHostList(hostsCount);
            List<Vm> vms = new ArrayList<Vm>();
            for (int i=0; i<n; i++) {
                int type = i / (int)Math.ceil(n / 4.0);
                vms.add(new HistoryVm(i, broker.getId(), Constants.VM_MIPS[type], Constants.VM_RAM[type],reserved));
            }
            List<Cloudlet> cloudlets = new ArrayList<Cloudlet>();
            List<String> manifest = new ArrayList<String>();
            manifest.add("vm_id,trace_file,sha256,vm_mips,vm_ram_mb,vm_bw_kbps");
            for (int i = 0; i < n; i++) {
                File file = workload.get(i);
                validateTrace(file);
                Cloudlet cl = new Cloudlet(i, Constants.CLOUDLET_LENGTH, 1, 300, 300,
                        new UtilizationModelPlanetLabInMemory(file.getAbsolutePath(), 300),
                        new UtilizationModelNull(), new UtilizationModelNull());
                cl.setUserId(broker.getId());
                cl.setVmId(i);
                cloudlets.add(cl);
                manifest.add(i + "," + file.getName() + "," + sha256(file.toPath()) + ","
                        + vms.get(i).getMips() + "," + vms.get(i).getRam() + ","
                        + vms.get(i).getCurrentRequestedBw());
            }
            Files.write(out.resolve("workload_manifest.csv"), manifest, StandardCharsets.UTF_8);
            PowerVmSelectionPolicy mc = new PowerVmSelectionPolicyMaximumCorrelation(
                    new PowerVmSelectionPolicyMinimumMigrationTime());
            PowerVmAllocationPolicyMigrationAbstract policy = name.equals("iqrmc")
                    ? new PowerVmAllocationPolicyMigrationInterQuartileRange(hosts, mc, 1.5,
                        new PowerVmAllocationPolicyMigrationStaticThreshold(hosts, mc, 0.7))
                    : name.equals("iqrmc_safe") ? new IqrMcNoDuplicatePolicy(hosts)
                    : new AdaptiveEnergyAwarePolicy(hosts, config);
            RecordingDatacenter dc = (RecordingDatacenter) Helper.createDatacenter(
                    "Datacenter", RecordingDatacenter.class, hosts, policy);
            dc.enforceResources=reserved;
            if(networkKbps>0) dc.network=new MigrationNetwork(hostsCount,networkKbps);
            if(reserved) dc.initializeMeasurements(vms);
            broker.submitVmList(vms);
            broker.submitCloudletList(cloudlets);
            CloudSim.terminateSimulation(LIMIT);
            long wallStart = System.nanoTime();
            double end = CloudSim.startSimulation();
            double wallSeconds = (System.nanoTime() - wallStart) / 1e9;
            CloudSim.stopSimulation();
            if (dc.initialPlacement.size() - 1 != n) throw new IllegalStateException("Not every VM was created");
            // PowerDatacenter integrates to its last update, just as the reference example does.
            double observed = dc.observationEnd();
            if (observed < LIMIT - 301) throw new IllegalStateException("Premature stop: " + observed);
            if(reserved) Metrics.requireFullCoverage(vms,hosts,observed);
            Metrics m = Metrics.compute(vms, hosts, observed);
            double energy = dc.getPower() / 3600000.0;
            String header = "case_id,group,day,seed,policy,hosts,vms,limit_s,last_update_s,energy_kwh,migrations,"
                    + "slatah,pdm,slav,overall_sla,esv_kwh,mean_active_hosts,wall_s,cooldown_s,prediction,created_vms,received_cloudlets";
            String row = String.format(Locale.US,
                    "%s,%s,%s,%d,%s,%d,%d,%.3f,%.3f,%.9f,%d,%.12f,%.12f,%.12f,%.12f,%.12f,%.6f,%.6f,%.1f,%s,%d,%d",
                    id, group, day, seed, name, hostsCount, n, LIMIT, observed, energy, dc.getMigrationCount(),
                    m.slatah, m.pdm, m.slatah*m.pdm, m.overall, energy*m.slatah*m.pdm,
                    m.activeHostSeconds/observed, wallSeconds, cooldown, prediction,
                    dc.initialPlacement.size() - 1, broker.getCloudletReceivedList().size());
            Files.write(out.resolve("metrics.csv"), Arrays.asList(header, row), StandardCharsets.UTF_8);
            Files.write(out.resolve("timeseries.csv"), dc.samples, StandardCharsets.UTF_8);
            Files.write(out.resolve("migrations.csv"), dc.migrations, StandardCharsets.UTF_8);
            Files.write(out.resolve("initial_placement.csv"), dc.initialPlacement, StandardCharsets.UTF_8);
            if(reserved) Files.write(out.resolve("resource_state.csv"), dc.resources, StandardCharsets.UTF_8);
            if(reserved) {
                List<String> intervals=new ArrayList<String>();
                intervals.add("host_id,start_s,end_s,from_utilization,to_utilization,from_on,to_on,energy_j,power_model");
                for(PowerHost host:hosts) intervals.addAll(((ReservedPowerHost)host).energyIntervals());
                Files.write(out.resolve("energy_intervals.csv"),intervals,StandardCharsets.UTF_8);
            }
            if(dc.network!=null) Files.write(out.resolve("network_reservations.csv"),dc.network.reservations,StandardCharsets.UTF_8);
            if (policy instanceof AdaptiveEnergyAwarePolicy)
                Files.write(out.resolve("decision_audit.csv"), ((AdaptiveEnergyAwarePolicy)policy).getAudit(), StandardCharsets.UTF_8);
            writeVmStates(out, vms);
            writeHostStates(out, hosts);
            Properties props = new Properties();
            props.setProperty("java.version", System.getProperty("java.version"));
            props.setProperty("cloudsim.version", "3.0.3");
            props.setProperty("seed.purpose", "deterministic trace subset and VM mapping only");
            props.setProperty("cloudsim.end.clock", Double.toString(end));
            props.setProperty("metrics.end", Double.toString(observed));
            props.setProperty("measurement.schema",reserved ? "2" : "legacy");
            if(reserved) {
                props.setProperty("metrics.start","0.0");
                props.setProperty("energy.integration","sampled CPU trapezoid; instantaneous occupancy transitions at events; no boot energy");
            }
            props.setProperty("cloudlet.length.mi", Integer.toString(Constants.CLOUDLET_LENGTH));
            props.setProperty("resource.model",reserved ? "full nominal RAM and BW reservation" : "legacy CPU-only dynamic RAM/BW");
            props.setProperty("network.core.kbps",Double.toString(networkKbps));
            props.setProperty("network.host.migration.share",Double.toString(MigrationNetwork.HOST_MIGRATION_SHARE));
            props.setProperty("network.tor.kbps",Double.toString(MigrationNetwork.TOR_KBPS));
            props.setProperty("adaptive.cooldown.s",Double.toString(config.cooldown));
            props.setProperty("adaptive.risk.weight",Double.toString(config.riskWeight));
            props.setProperty("adaptive.duration.weight",Double.toString(config.durationWeight));
            props.setProperty("adaptive.payback.s",Double.toString(config.horizon));
            props.setProperty("adaptive.low.load",Double.toString(config.lowLoad));
            props.setProperty("adaptive.prediction",Boolean.toString(config.prediction));
            try (Writer w = Files.newBufferedWriter(out.resolve("run.properties"), StandardCharsets.UTF_8)) {
                props.store(w, "Experiment provenance");
            }
            progress.printf(Locale.US, "  %.4f kWh, %d migrations, overall SLA %.4f%%, SLAV %.8f, %.1fs%n",
                    energy, dc.getMigrationCount(), m.overall*100, m.slatah*m.pdm, wallSeconds);
        } finally {
            log.close();
            System.setOut(console);
            Log.setOutput(console);
        }
    }

    private static void validateTrace(File file) throws IOException {
        List<String> rows = Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
        if (rows.size() < 288) throw new IOException("Fewer than 288 samples: " + file);
        for (int i=0; i<288; i++) {
            int v = Integer.parseInt(rows.get(i).trim());
            if (v < 0 || v > 100) throw new IOException("CPU sample outside [0,100]");
        }
    }
    static List<PowerHost> reservedHosts(int count) {
        List<PowerHost> hosts=new ArrayList<PowerHost>();
        for(int i=0;i<count;i++) {
            int t=i%Constants.HOST_TYPES;
            List<Pe> pes=new ArrayList<Pe>();
            for(int j=0;j<Constants.HOST_PES[t];j++) pes.add(new Pe(j,new PeProvisionerSimple(Constants.HOST_MIPS[t])));
            hosts.add(new ReservedPowerHost(i,new RamProvisionerSimple(Constants.HOST_RAM[t]),
                new BwProvisionerSimple(Constants.HOST_BW),Constants.HOST_STORAGE,pes,
                new VmSchedulerTimeSharedOverSubscription(pes),Constants.HOST_POWER[t]));
        }
        return hosts;
    }

    private static String sha256(Path file) throws Exception {
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file));
        StringBuilder s = new StringBuilder();
        for (byte b : hash) s.append(String.format("%02x", b & 255));
        return s.toString();
    }

    private static void writeVmStates(Path out, List<Vm> vms) throws IOException {
        try (PrintWriter w = new PrintWriter(out.resolve("vm_state.csv").toFile(), "UTF-8")) {
            w.println("vm_id,time_s,allocated_mips,requested_mips,in_migration");
            for (Vm vm : vms) for (VmStateHistoryEntry e : vm.getStateHistory())
                w.printf(Locale.US, "%d,%.6f,%.9f,%.9f,%s%n", vm.getId(), e.getTime(),
                        e.getAllocatedMips(), e.getRequestedMips(), e.isInMigration());
        }
    }
    private static void writeHostStates(Path out, List<PowerHost> hosts) throws IOException {
        try (PrintWriter w = new PrintWriter(out.resolve("host_state.csv").toFile(), "UTF-8")) {
            w.println("host_id,time_s,allocated_mips,requested_mips,active");
            for (PowerHost h : hosts) for (HostStateHistoryEntry e : h.getStateHistory())
                w.printf(Locale.US, "%d,%.6f,%.9f,%.9f,%s%n", h.getId(), e.getTime(),
                        e.getAllocatedMips(), e.getRequestedMips(), e.isActive());
        }
    }

    static final class Metrics {
        double slatah, pdm, overall, activeHostSeconds;
        static void requireFullCoverage(List<Vm> vms,List<PowerHost> hosts,double end) {
            if(Math.abs(end-LIMIT)>1e-8) throw new IllegalStateException("Incomplete measurement endpoint");
            for(Vm vm:vms) {
                List<VmStateHistoryEntry> h=vm.getStateHistory();
                if(h.isEmpty() || h.get(0).getTime()!=0 || Math.abs(h.get(h.size()-1).getTime()-end)>1e-8)
                    throw new IllegalStateException("Incomplete VM history: "+vm.getId());
                double previous=-1;
                for(VmStateHistoryEntry e:h) {
                    if(!Double.isFinite(e.getTime()) || e.getTime()<=previous || e.getTime()>end)
                        throw new IllegalStateException("Invalid VM history time: "+vm.getId());
                    previous=e.getTime();
                }
            }
            for(PowerHost host:hosts) {
                List<HostStateHistoryEntry> h=host.getStateHistory();
                if(h.isEmpty() || h.get(0).getTime()!=0 || Math.abs(h.get(h.size()-1).getTime()-end)>1e-8)
                    throw new IllegalStateException("Incomplete host history: "+host.getId());
                double previous=-1;
                for(HostStateHistoryEntry e:h) {
                    if(!Double.isFinite(e.getTime()) || e.getTime()<=previous || e.getTime()>end)
                        throw new IllegalStateException("Invalid host history time: "+host.getId());
                    previous=e.getTime();
                }
            }
        }
        static Metrics compute(List<Vm> vms, List<PowerHost> hosts, double end) {
            Metrics m = new Metrics();
            double requested = 0, allocated = 0, migrationDeficit = 0, hostDeficitTime = 0;
            for (Vm vm : vms) {
                List<VmStateHistoryEntry> history = vm.getStateHistory();
                for (int i=0; i<history.size(); i++) {
                    VmStateHistoryEntry e = history.get(i);
                    double next = i+1 < history.size() ? history.get(i+1).getTime() : end;
                    double dt = Math.max(0, Math.min(next,end)-e.getTime());
                    requested += e.getRequestedMips()*dt;
                    allocated += e.getAllocatedMips()*dt;
                    if (e.isInMigration()) migrationDeficit += Math.max(0,e.getRequestedMips()-e.getAllocatedMips())*dt;
                }
            }
            for (PowerHost host : hosts) {
                List<HostStateHistoryEntry> history = host.getStateHistory();
                for (int i=0; i<history.size(); i++) {
                    HostStateHistoryEntry e = history.get(i);
                    double next = i+1 < history.size() ? history.get(i+1).getTime() : end;
                    double dt = Math.max(0, Math.min(next,end)-e.getTime());
                    if (e.isActive()) {
                        m.activeHostSeconds += dt;
                        if (e.getAllocatedMips()+1e-6 < e.getRequestedMips()) hostDeficitTime += dt;
                    }
                }
            }
            if (requested <= 0 || m.activeHostSeconds <= 0) throw new IllegalStateException("Empty metrics");
            m.overall = Math.max(0,(requested-allocated)/requested);
            m.pdm = migrationDeficit/requested;
            m.slatah = hostDeficitTime/m.activeHostSeconds;
            return m;
        }
    }
}
