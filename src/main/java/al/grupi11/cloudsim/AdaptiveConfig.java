package al.grupi11.cloudsim;

/** All project-specific tuning values; no future workload values are read. */
public final class AdaptiveConfig {
    public final double cooldown, riskWeight, durationWeight, horizon, lowLoad, migrationKbps;
    public final boolean prediction;
    public AdaptiveConfig(double cooldown, boolean prediction) {
        this(cooldown,prediction,0.20,0.05,1800,0.40,Double.POSITIVE_INFINITY);
    }
    public AdaptiveConfig(double c, boolean p, double r, double d, double h, double low, double bw) {
        if(c<0 || r<0 || d<0 || h<0 || low<=0 || low>=1 || bw<=0)
            throw new IllegalArgumentException("Invalid adaptive configuration");
        cooldown=c; prediction=p; riskWeight=r; durationWeight=d;
        horizon=h; lowLoad=low; migrationKbps=bw;
    }
}
