package al.grupi11.cloudsim;

import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.regex.*;

/** Local viewer of actual CloudSim CSV output. Simulations execute in separate JVMs. */
public final class DashboardServer {
    private static final Path ROOT=Paths.get("").toAbsolutePath().normalize();
    private static final int PORT=8765;
    private static volatile byte[] snapshot;
    private static volatile boolean running;
    private static volatile int phase,version=1;
    private static volatile long started,finished;
    private static volatile String message="Rezultatet janë gati për t'u shikuar.";
    private static final List<String> console=Collections.synchronizedList(new ArrayList<String>());
    private static final String[] POLICIES={"iqrmc_safe","adaptive"};
    private static final String CUSTOM="custom_reserved_20110303_s11_";

    public static void main(String[] args) throws Exception {
        if(!Files.isDirectory(ROOT.resolve("workload"))) throw new IOException("Niseni nga dosja CloudSim_Grupi11.");
        String prefix=Files.exists(ROOT.resolve("results/"+CUSTOM+"adaptive/metrics.csv"))
                &&Files.exists(ROOT.resolve("results/"+CUSTOM+"iqrmc_safe/metrics.csv"))?CUSTOM:"enh_main_20110303_s11_";
        snapshot=bytes(loadSnapshot(prefix));
        HttpServer server=HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"),PORT),0);
        server.createContext("/",DashboardServer::handle);
        server.setExecutor(Executors.newFixedThreadPool(4));
        server.start();
        System.out.println("CloudSim interface: http://127.0.0.1:"+PORT);
    }
    private static void handle(HttpExchange ex) throws IOException {
        try {
            String route=ex.getRequestURI().getPath();
            if(route.equals("/api/health")) {
                send(ex,200,"application/json",bytes(map("app","cloudsim-grupi11","ready",true)));return;
            }
            if(route.equals("/api/status")) {send(ex,200,"application/json",bytes(status()));return;}
            if(route.equals("/api/data")) {send(ex,200,"application/json",snapshot);return;}
            if(route.equals("/api/run")) {
                if(!ex.getRequestMethod().equals("POST")) {send(ex,405,"text/plain",utf("POST required"));return;}
                String origin=ex.getRequestHeaders().getFirst("Origin");
                if(origin!=null&&!origin.equals("http://127.0.0.1:"+PORT)&&!origin.equals("http://localhost:"+PORT)) {
                    send(ex,403,"text/plain",utf("Local origin required"));return;
                }
                synchronized(DashboardServer.class) {
                    if(running) {send(ex,409,"application/json",bytes(map("error","Simulimi është në ekzekutim.")));return;}
                    running=true;phase=0;started=System.currentTimeMillis();finished=0;console.clear();
                    message="Po nis Java/CloudSim...";
                }
                Thread job=new Thread(DashboardServer::runDemo,"cloudsim-demo");job.setDaemon(true);job.start();
                send(ex,202,"application/json",bytes(map("started",true)));return;
            }
            if(!ex.getRequestMethod().equals("GET")) {send(ex,405,"text/plain",utf("GET required"));return;}
            Path file;
            if(route.equals("/")) file=ROOT.resolve("interface/index.html");
            else if(route.startsWith("/files/")) {
                String rel=route.substring(7);
                if(!rel.startsWith("dokumente/")&&!rel.startsWith("results/")) {send(ex,404,"text/plain",utf("Not found"));return;}
                file=ROOT.resolve(rel).normalize();
            } else file=ROOT.resolve("interface").resolve(route.substring(1)).normalize();
            if(!file.startsWith(ROOT)||!Files.isRegularFile(file)) {send(ex,404,"text/plain",utf("Not found"));return;}
            if(!route.startsWith("/files/")&&!file.startsWith(ROOT.resolve("interface"))) {send(ex,404,"text/plain",utf("Not found"));return;}
            send(ex,200,mime(file),Files.readAllBytes(file));
        } catch(Exception e) {send(ex,500,"application/json",bytes(map("error",e.toString())));}
        finally {ex.close();}
    }
    private static void runDemo() {
        try {
            String java=Paths.get(System.getProperty("java.home"),"bin",
                    System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win")?"java.exe":"java").toString();
            String cp=ROOT.resolve("build/classes")+System.getProperty("path.separator")
                    +ROOT.resolve("lib").toString()+File.separator+"*";
            for(int i=0;i<POLICIES.length;i++) {
                phase=i;message="CloudSim: "+(i==0?"IQR-MC":"AEA-IQR-MC");
                Process p=new ProcessBuilder(java,"-Xmx2g","-cp",cp,"al.grupi11.cloudsim.ExperimentRunner",
                        "reserved-single","20110303","11","120","80",POLICIES[i],"1800")
                        .directory(ROOT.toFile()).redirectErrorStream(true).start();
                try(BufferedReader r=new BufferedReader(new InputStreamReader(p.getInputStream(),StandardCharsets.UTF_8))) {
                    String line;while((line=r.readLine())!=null) {console.add(line);System.out.println(line);}
                }
                if(p.waitFor()!=0) throw new IOException("Java/CloudSim raportoi gabim. Shih regjistrin.");
            }
            byte[] next=bytes(loadSnapshot(CUSTOM));
            snapshot=next;version++;phase=2;message="Ekzekutimi përfundoi. Rezultatet e reja u ngarkuan.";
        } catch(Exception e) {message="Gabim: "+e.getMessage();console.add(e.toString());}
        finally {finished=System.currentTimeMillis();running=false;}
    }
    private static Map<String,Object> status() {
        double clock=0;
        if(running&&phase<2) {
            Path log=ROOT.resolve("results/"+CUSTOM+POLICIES[phase]+"/simulation.log");
            try {
                if(Files.exists(log)&&Files.getLastModifiedTime(log).toMillis()>=started-500) {
                    byte[] raw=Files.readAllBytes(log);
                    String tail=new String(raw,Math.max(0,raw.length-3000),Math.min(3000,raw.length),StandardCharsets.UTF_8);
                    Matcher m=Pattern.compile("\\d+\\.\\d+").matcher(tail);
                    while(m.find()) clock=Math.min(86400,Double.parseDouble(m.group()));
                }
            } catch(IOException ignored) { }
        }
        List<String> lines;
        synchronized(console) {lines=new ArrayList<String>(console.subList(Math.max(0,console.size()-15),console.size()));}
        double progress=running?Math.min(99.9,(phase+clock/86400)*50):(finished>0&&phase==2?100:0);
        return map("running",running,"message",message,"phase",phase,"progress",progress,"simClock",clock,
                   "version",version,"elapsedSeconds",started==0?0:((finished>0?finished:System.currentTimeMillis())-started)/1000.0,
                   "console",lines);
    }
    private static Map<String,Object> loadSnapshot(String prefix) throws IOException {
        List<Object> policies=new ArrayList<Object>();
        for(String policy:POLICIES) policies.add(loadPolicy(prefix+policy,policy));
        return map("title","CloudSim, Grupi 11","hosts",80,"vms",120,"duration",86400,
                "day","20110303","seed",11,"loadedAt",System.currentTimeMillis(),"policies",policies);
    }
    private static Map<String,Object> loadPolicy(String id,String policy) throws IOException {
        Path dir=ROOT.resolve("results/"+id);
        List<String[]> metric=csv(dir.resolve("metrics.csv"));
        Map<String,Object> metrics=new LinkedHashMap<String,Object>();
        for(int i=0;i<metric.get(0).length;i++) {
            String val=metric.get(1)[i];
            try {metrics.put(metric.get(0)[i],Double.parseDouble(val));}
            catch(NumberFormatException e) {metrics.put(metric.get(0)[i],val);}
        }
        List<Object> vms=new ArrayList<Object>();
        List<String[]> manifest=csv(dir.resolve("workload_manifest.csv"));
        for(int i=1;i<manifest.size();i++) {
            String[] r=manifest.get(i);vms.add(map("id",Integer.parseInt(r[0]),"mips",Double.parseDouble(r[3]),"ram",Integer.parseInt(r[4])));
        }
        int[] initial=new int[120];Arrays.fill(initial,-1);
        List<String[]> placements=csv(dir.resolve("initial_placement.csv"));
        for(int i=1;i<placements.size();i++) initial[Integer.parseInt(placements.get(i)[0])]=Integer.parseInt(placements.get(i)[1]);
        List<Object> moves=new ArrayList<Object>();
        List<String[]> migrations=csv(dir.resolve("migrations.csv"));
        for(int i=1;i<migrations.size();i++) {
            String[] r=migrations.get(i);moves.add(map("time",Double.parseDouble(r[0]),"vm",Integer.parseInt(r[1]),
                    "source",Integer.parseInt(r[2]),"target",Integer.parseInt(r[3])));
        }
        @SuppressWarnings("unchecked") List<double[]>[] histories=new List[80];
        for(int h=0;h<80;h++) histories[h]=new ArrayList<double[]>();
        try(BufferedReader r=Files.newBufferedReader(dir.resolve("host_state.csv"),StandardCharsets.UTF_8)) {
            r.readLine();String line;
            while((line=r.readLine())!=null) {
                String[] row=line.split(",",-1);int h=Integer.parseInt(row[0]);
                histories[h].add(new double[]{Double.parseDouble(row[1]),Double.parseDouble(row[2])});
            }
        }
        TreeMap<Double,String[]> samples=new TreeMap<Double,String[]>();
        List<String[]> series=csv(dir.resolve("timeseries.csv"));
        for(int i=1;i<series.size();i++) samples.put(Double.parseDouble(series.get(i)[0]),series.get(i));
        List<Object> frames=new ArrayList<Object>();int[] cursor=new int[80];
        for(int step=0;step<=288;step++) {
            double time=step==0?0:step==288?86400:step*300+.1;
            Map.Entry<Double,String[]> sample=samples.floorEntry(time+1e-6);
            double energy=sample==null?0:Double.parseDouble(sample.getValue()[1]);
            int active=sample==null?0:Integer.parseInt(sample.getValue()[2]);
            long[] cpu=new long[80];
            for(int h=0;h<80;h++) {
                List<double[]> hs=histories[h];
                while(cursor[h]+1<hs.size()&&hs.get(cursor[h]+1)[0]<=time+1e-6) cursor[h]++;
                if(!hs.isEmpty()&&hs.get(cursor[h])[0]<=time+1e-6)
                    cpu[h]=Math.round(1000*hs.get(cursor[h])[1]/(h%2==0?3720:5320));
            }
            frames.add(map("time",time,"energy",energy,"activeHosts",active,"cpuPermille",cpu));
        }
        return map("id",policy,"label",policy.equals("adaptive")?"AEA-IQR-MC":"IQR-MC",
                "caseId",id,"metrics",metrics,"vms",vms,"initial",initial,"moves",moves,"frames",frames);
    }
    private static List<String[]> csv(Path path) throws IOException {
        List<String[]> out=new ArrayList<String[]>();
        try(BufferedReader r=Files.newBufferedReader(path,StandardCharsets.UTF_8)) {
            String line;while((line=r.readLine())!=null) if(!line.isEmpty())out.add(line.split(",",-1));
        }
        return out;
    }
    private static Map<String,Object> map(Object... values) {
        Map<String,Object> m=new LinkedHashMap<String,Object>();
        for(int i=0;i<values.length;i+=2)m.put((String)values[i],values[i+1]);return m;
    }
    private static String json(Object v) {
        if(v==null)return "null";
        if(v instanceof String) {
            StringBuilder b=new StringBuilder("\"");
            for(char c:((String)v).toCharArray()) {
                if(c=='"'||c=='\\')b.append('\\').append(c);
                else if(c=='\n')b.append("\\n");else if(c=='\r')b.append("\\r");
                else if(c=='\t')b.append("\\t");else if(c<32)b.append(String.format("\\u%04x",(int)c));else b.append(c);
            }
            return b.append('"').toString();
        }
        if(v instanceof Number||v instanceof Boolean)return v.toString();
        if(v instanceof Map) {
            List<String> parts=new ArrayList<String>();
            for(Map.Entry<?,?> e:((Map<?,?>)v).entrySet())parts.add(json(e.getKey().toString())+":"+json(e.getValue()));
            return "{"+String.join(",",parts)+"}";
        }
        if(v instanceof Iterable) {
            List<String> parts=new ArrayList<String>();for(Object x:(Iterable<?>)v)parts.add(json(x));
            return "["+String.join(",",parts)+"]";
        }
        if(v.getClass().isArray()) {
            List<String> parts=new ArrayList<String>();
            for(int i=0;i<java.lang.reflect.Array.getLength(v);i++)parts.add(json(java.lang.reflect.Array.get(v,i)));
            return "["+String.join(",",parts)+"]";
        }
        throw new IllegalArgumentException("Unsupported JSON value: "+v.getClass());
    }
    private static byte[] utf(String s) {return s.getBytes(StandardCharsets.UTF_8);}
    private static byte[] bytes(Object o) {return utf(json(o));}
    private static void send(HttpExchange ex,int code,String type,byte[] data) throws IOException {
        ex.getResponseHeaders().set("Content-Type",type+(type.startsWith("text/")||type.equals("application/json")?"; charset=utf-8":""));
        ex.getResponseHeaders().set("Cache-Control","no-store");
        ex.getResponseHeaders().set("X-Content-Type-Options","nosniff");
        ex.sendResponseHeaders(code,data.length);
        try(OutputStream out=ex.getResponseBody()){out.write(data);}
    }
    private static String mime(Path p) {
        String name=p.getFileName().toString();
        if(name.endsWith(".html"))return "text/html";
        if(name.endsWith(".css"))return "text/css";
        if(name.endsWith(".js"))return "text/javascript";
        if(name.endsWith(".json"))return "application/json";
        if(name.endsWith(".csv"))return "text/csv";
        if(name.endsWith(".pdf"))return "application/pdf";
        if(name.endsWith(".png"))return "image/png";
        if(name.endsWith(".svg"))return "image/svg+xml";
        return "application/octet-stream";
    }
}
