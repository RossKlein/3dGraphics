package Ross.Modules.scene;
import Ross.Modules.*; import java.util.*;
public class Load { public static void all(SceneFeature f, JobScheduler s) throws Exception { JobGroup g=new JobGroup("r"); List<Job> p=new ArrayList<>(); f.load(new FeatureLoader(s,g,null,p)); while(g.inFlight()>0){ s.drainGl(20); Thread.sleep(5);} s.drainGl(1e6); } }
