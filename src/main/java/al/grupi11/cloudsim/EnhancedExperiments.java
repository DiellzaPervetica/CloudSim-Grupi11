package al.grupi11.cloudsim;

import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Separate calibration day, then locked parameters on three held-out workload days. */
public final class EnhancedExperiments {
    public static AdaptiveConfig locked(Path root) throws IOException {
        String json=new String(Files.readAllBytes(root.resolve("results/calibration_selection.json")),StandardCharsets.UTF_8);
        java.util.regex.Matcher c=java.util.regex.Pattern.compile("\\\"cooldown_s\\\":([0-9.]+)").matcher(json);
        java.util.regex.Matcher r=java.util.regex.Pattern.compile("\\\"risk_weight\\\":([0-9.]+)").matcher(json);
        if(!c.find() || !r.find()) throw new IOException("Run enhanced calibration first");
        return cfg(Double.parseDouble(c.group(1)),Double.parseDouble(r.group(1)),1800,.4,true,10000000);
    }
    private static final double CORE=10000000;
    static AdaptiveConfig cfg(double cooldown,double risk,double horizon,double low,boolean prediction,double core) {
        return new AdaptiveConfig(cooldown,prediction,risk,0.05,horizon,low,core);
    }
    static Map<String,String> metrics(Path root,String group,String day,int seed,String policy) throws IOException {
        List<String> lines=Files.readAllLines(root.resolve("results/"+group+"_"+day+"_s"+seed+"_"+policy+"/metrics.csv"),StandardCharsets.UTF_8);
        String[] k=lines.get(0).split(","),v=lines.get(1).split(",");
        Map<String,String> m=new HashMap<String,String>(); for(int i=0;i<k.length;i++) m.put(k[i],v[i]); return m;
    }
    static double value(Map<String,String> m,String key) { return Double.parseDouble(m.get(key)); }
    public static void run(Path root,PrintWriter out) throws Exception {
        String train="20110322";
        double baseE=0,baseM=0;
        for(int seed:new int[]{11,22}) {
            ExperimentRunner.run(root,train,seed,120,80,"iqrmc_safe","enh_train_base",out,true,CORE,cfg(900,.2,1800,.4,true,CORE));
            Map<String,String> b=metrics(root,"enh_train_base",train,seed,"iqrmc_safe");
            baseE+=value(b,"energy_kwh")/2; baseM+=value(b,"migrations")/2;
        }
        List<String> tuning=new ArrayList<String>();
        tuning.add("config,cooldown_s,risk_weight,mean_energy_kwh,mean_migrations,mean_cpu_deficit,score");
        double best=Double.POSITIVE_INFINITY; AdaptiveConfig selected=null; String selectedId="";
        for(double risk:new double[]{0,.2,.4}) for(double cooldown:new double[]{0,900,1800}) {
            String id="enh_train_r"+(int)(risk*10)+"c"+(int)cooldown;
            AdaptiveConfig c=cfg(cooldown,risk,1800,.4,true,CORE);
            double e=0,m=0,sla=0;
            for(int seed:new int[]{11,22}) {
                ExperimentRunner.run(root,train,seed,120,80,"adaptive",id,out,true,CORE,c);
                Map<String,String> row=metrics(root,id,train,seed,"adaptive");
                e+=value(row,"energy_kwh")/2; m+=value(row,"migrations")/2; sla+=value(row,"overall_sla")/2;
            }
            // Fixed engineering utility, declared before held-out runs. A CPU deficit
            // of 0.001 contributes 0.1, a baseline's migrations contribute 0.05.
            double score=e/baseE+.05*m/Math.max(1,baseM)+100*sla;
            tuning.add(String.format(Locale.US,"%s,%.0f,%.2f,%.9f,%.3f,%.12f,%.9f",id,cooldown,risk,e,m,sla,score));
            if(score<best) { best=score; selected=c; selectedId=id; }
        }
        Files.write(root.resolve("results/calibration.csv"),tuning,StandardCharsets.UTF_8);
        String json=String.format(Locale.US,"{\"training_day\":\"%s\",\"training_seeds\":[11,22],\"selected\":\"%s\",\"cooldown_s\":%.0f,\"risk_weight\":%.2f,\"score\":%.9f,\"objective\":\"E/E_baseline + 0.05*M/M_baseline + 100*CPU_deficit\",\"tie_break\":\"first in fixed ascending grid order\",\"test_days\":[\"20110303\",\"20110306\",\"20110309\"]}",train,selectedId,selected.cooldown,selected.riskWeight,best);
        Files.write(root.resolve("results/calibration_selection.json"),Arrays.asList(json),StandardCharsets.UTF_8);
        out.println("LOCKED calibration: "+json);
        for(String day:new String[]{"20110303","20110306","20110309"})
            for(int seed:new int[]{11,22,33,44,55}) for(String p:new String[]{"iqrmc_safe","adaptive"})
                ExperimentRunner.run(root,day,seed,120,80,p,"enh_main",out,true,CORE,selected);
        AdaptiveConfig slow=cfg(selected.cooldown,selected.riskWeight,1800,.4,true,50000);
        for(int seed:new int[]{11,22,33,44,55}) for(String p:new String[]{"iqrmc_safe","adaptive"})
            ExperimentRunner.run(root,"20110303",seed,120,80,p,"enh_network_50m",out,true,50000,slow);
        String[] labels={"noPrediction","cooldown0","risk0","horizon900","horizon3600","lowLoad60"};
        AdaptiveConfig[] ablations={
            cfg(selected.cooldown,selected.riskWeight,1800,.4,false,CORE),
            cfg(0,selected.riskWeight,1800,.4,true,CORE),
            cfg(selected.cooldown,0,1800,.4,true,CORE),
            cfg(selected.cooldown,selected.riskWeight,900,.4,true,CORE),
            cfg(selected.cooldown,selected.riskWeight,3600,.4,true,CORE),
            cfg(selected.cooldown,selected.riskWeight,1800,.6,true,CORE)};
        for(int i=0;i<labels.length;i++) for(int seed:new int[]{11,22})
            ExperimentRunner.run(root,"20110303",seed,120,80,"adaptive","enh_ablation_"+labels[i],out,true,CORE,ablations[i]);
    }
}
