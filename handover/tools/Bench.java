import Ross.Instance.features.sea.SeaRenderer; import Ross.Instance.features.sky.SkyRenderer; import Ross.Instance.features.terrain.TerrainRenderer;
import Ross.Modules.*; import Ross.Modules.config.SceneConfig; import Ross.Modules.math.*; import Ross.Modules.render.*; import Ross.Modules.view.FrameSnapshot;
import Ross.Modules.world.terrain.*; import Ross.Modules.world.terrain.region.*; import Ross.Modules.world.terrain.stream.*;
import org.lwjgl.glfw.GLFW; import org.lwjgl.opengl.GL; import java.util.*;
import static org.lwjgl.opengl.GL33.*;
/** Time on the graphics card for a frame at fixed views. Arguments: width height frames rocks(0/1), then name,x,z,height above ground,yaw,distance. */
public class Bench {
  static int W, H, N;
  public static void main(String[] a) throws Exception {
    W=Integer.parseInt(a[0]); H=Integer.parseInt(a[1]); N=Integer.parseInt(a[2]); boolean rocks=a[3].equals("1");
    long seed=-2401053089206453570L; float tod=0.42f;
    GLFW.glfwInit(); GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE,0); long win=GLFW.glfwCreateWindow(W,H,"bench",0,0); GLFW.glfwMakeContextCurrent(win); GLFW.glfwSwapInterval(0); GL.createCapabilities();
    System.out.println("card: "+glGetString(GL_RENDERER));
    GpuScope gpu=new GpuScope(); TerrainStore store=new TerrainStore(); TerrainPipeline pipe=new TerrainPipeline(seed); TerrainStreamer st=new TerrainStreamer(pipe,store);
    JobScheduler sch=new JobScheduler(8,7); JobGroup g=new JobGroup("t"); TerrainRenderer tr=new TerrainRenderer(store,pipe.rocks.character().dry(),pipe.rocks.character().damp());
    RenderFeature sky=new SkyRenderer(), sea=new SeaRenderer(); for(RenderFeature f:List.of(sky,tr,sea)) f.init(gpu); Soils.load(tr,seed);
    List<RenderFeature> bare=List.of(sky,tr,sea), full=bare;
    if(rocks){ long t=System.nanoTime(); var rf=new Ross.Instance.features.rocks.RockFeature(new Ross.Modules.made.MadeStore(java.nio.file.Path.of("made")),pipe.rocks,store,tr); rf.renderer().init(gpu); Ross.Modules.scene.Load.all(rf,sch); full=List.of(sky,tr,rf.renderer(),sea); System.out.printf("rocks %.1f s%n",(System.nanoTime()-t)/1e9); }
    Renderer r=new Renderer(W,H,false,2048,1500f); r.toggleShadows(); int[] q=new int[4]; glGenQueries(q);
    Map<RegionCoord,Region> m=new HashMap<>(); Regions regions=c->m.computeIfAbsent(c,k->pipe.region(k,()->false));
    for(int i=4;i<a.length;i++){ String[] p=a[i].split(","); double tx=Double.parseDouble(p[1]),tz=Double.parseDouble(p[2]),up=Double.parseDouble(p[3]),yaw=Math.toRadians(Double.parseDouble(p[4])),dist=Double.parseDouble(p[5]);
      double x=tx-Math.sin(yaw)*dist,z=tz-Math.cos(yaw)*dist;
      var probe=pipe.surface.probe(regions,Math.min(x,tx)-1,Math.min(z,tz)-1,Math.max(x,tx)+1,Math.max(z,tz)+1); probe.moveTo(tx,tz); double ground=Math.max(0,probe.height()); probe.moveTo(x,z); float y=(float)Math.max(ground+up,probe.height()+Math.min(up,3));
      double pitch=Math.toDegrees(Math.atan2(y-ground,dist));
      for(Job j:st.update(x,z)){j.group=g;sch.submit(j);} g.awaitIdle();
      Quaternion bq=null; double bs=-9,cp=Math.cos(Math.toRadians(pitch));
      for(int k=0;k<16;k++){Quaternion o=new Quaternion(); Quaternion qp=o.rotation(1,0,0,(float)((k&1)==0?pitch:-pitch)), qy=o.rotation(0,1,0,(float)(((k&2)==0?1:-1)*Math.toDegrees(yaw)+((k&4)==0?0:180))); o=((k&8)==0?o.mult(qp,qy):o.mult(qy,qp)).normalize(); Mat4f v=o.toMatrix();
        Vec4f d=v.matrixVecMult(v,new Vec4f((float)(Math.sin(yaw)*cp),(float)-Math.sin(Math.toRadians(pitch)),(float)(Math.cos(yaw)*cp),0)), u=v.matrixVecMult(v,new Vec4f(0,1,0,0)); double sc=-d.z+u.y-Math.abs(u.x); if(sc>bs){bs=sc;bq=o;}}
      SceneConfig cf=SceneConfig.OVERWORLD; float asp=(float)W/H; Mat4f view=bq.toMatrix(),proj=new Mat4f().infinitePerspective(70,asp,cf.nearPlane()); float an=(float)((tod-.5f)*2*Math.PI); Vec3f sun=new Vec3f((float)Math.sin(an),(float)Math.cos(an),.85f).normalize();
      FrameSnapshot fr=new FrameSnapshot(view,proj,new Vec3f((float)x,y,(float)z),tod,sun,0f,new Vec3f(1f,.95f,.78f),cf.hazeStart(),-1f,-1f,cf.hazeDensity(),asp,70);
      StringBuilder out=new StringBuilder(p[0]+":");
      out.append(String.format(" ground %.2f ms",time(r,fr,bare,win,q)));
      if(rocks) out.append(String.format(", with rocks %.2f ms",time(r,fr,full,win,q)));
      r.toggleShadows(); out.append(String.format(", with shadows %.2f ms",time(r,fr,full,win,q))); r.toggleShadows();
      System.out.println(out+(glGetError()==0?"":" GL ERROR")); }
    sch.shutdown(); GLFW.glfwTerminate(); System.exit(0); }
  /** Median over N frames, after as many again to warm up. The queries are read four frames late, so nothing waits. */
  static double time(Renderer r, FrameSnapshot fr, List<RenderFeature> fs, long win, int[] q){
    double[] ms=new double[N]; int got=0;
    for(int k=0;k<2*N+4;k++){ int id=q[k&3]; if(k>=4){ double t=glGetQueryObjecti64(id,GL_QUERY_RESULT)/1e6; if(k-4>=N && got<N) ms[got++]=t; }
      glBeginQuery(GL_TIME_ELAPSED,id); r.draw(fr,fs,List.of(),.016); glEndQuery(GL_TIME_ELAPSED); GLFW.glfwSwapBuffers(win); }
    for(int id:q) glGetQueryObjecti64(id,GL_QUERY_RESULT);
    Arrays.sort(ms,0,got); return ms[got/2]; }
}
