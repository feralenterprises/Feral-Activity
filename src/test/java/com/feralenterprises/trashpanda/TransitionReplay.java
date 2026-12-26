package com.feralenterprises.trashpanda;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.ScenarioTest.Sim;
import java.util.*;
public final class TransitionReplay {
 static void select(Sim s,Object[] r) {
  int id=(int)r[3]; String type=(String)r[2];
  switch (type) {
   case "boss":case "target":s.service.npcTarget(id,(String)r[4],s.now);break;
   case "screen":s.service.activityScreen(id,true,s.now);break;
   case "animation":s.service.animation(id,s.now);break;
   case "item":s.item(id,1);break;
   case "progress":s.service.progress(id,1,s.now);break;
   case "object":s.service.courseObject(id,s.now);break;
  }
  for(int n=0;n<(type.equals("skill")?3:1);n++)s.gain((String)r[1],10);
 }
 public static void main(String[] args) {
  var entries=RegistrationTest.entries();int total=0,errors=0;
  var keys=new HashMap<String,String>();
  for(var row:entries){
   Sim s=new Sim().login(new Character(),Map.of((String)row[1],1000),Map.of());
   s.service.seedSignals(i->0); select(s,row);
   keys.put((String)row[0],s.live().getKey());
  }
  for(var a:entries)for(var b:entries) {
   if(a==b)continue;
   total++;
   var xp=new HashMap<String,Integer>();
   xp.put((String)a[1],1000); xp.put((String)b[1],1000);
   Sim s=new Sim().login(new Character(),xp,Map.of()); s.service.seedSignals(i->0);select(s,a);
   if(a[2].equals("screen"))s.service.activityScreen((int)a[3],false,s.now);
   s.now+=b[2].equals("skill")?20000:2000;s.service.tick(s.now);
   select(s,b);
   if(!keys.get(b[0]).equals(s.live().getKey()) || s.live().getKills()!=0 ){
    System.out.println("FAIL "+a[0]+" -> "+b[0]+" instead "+s.live().getKey());errors++;
   }
  }
  System.out.println(total+" transitions, "+errors+" errors"); if(errors>0 || total != 15252)throw new AssertionError(total+" transitions, "+errors+" errors");
 }
}
