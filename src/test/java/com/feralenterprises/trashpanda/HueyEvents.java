package com.feralenterprises.trashpanda;
import java.util.*;
import net.runelite.api.*;
import net.runelite.api.events.*;
import net.runelite.client.events.ServerNpcLoot;
import net.runelite.client.events.NpcLootReceived;
import net.runelite.client.game.ItemStack;
import static net.runelite.api.gameval.NpcID.*;
import static com.feralenterprises.trashpanda.CallbackReplay.*;
public final class HueyEvents {
 static NPCComposition npc = fake(NPCComposition.class,(m,a) -> {
  if(m.equals("getId"))return npcID;
  if(m.equals("getName"))return name;
  throw new AssertionError(m);
 });
 static void hit(boolean mine,int amount){
  HitsplatApplied e=new HitsplatApplied();e.setActor(target);
  e.setHitsplat(fake(Hitsplat.class,(m,a)->{
   if(m.equals("isMine"))return mine;
   if(m.equals("getAmount"))return amount;
   throw new AssertionError(m);
  }));
  plugin.onHitsplatApplied(e);
 }
 static void award(){
  var items=new ArrayList<>(List.of(new ItemStack(995,2000),new ItemStack(995,240),new ItemStack(30085,3)));
  plugin.onServerNpcLoot(new ServerNpcLoot(npc,items));items.clear();
 }
 static void floor(){
  plugin.onNpcLootReceived(new NpcLootReceived(target,List.of(new ItemStack(995,784))));
 }
 public static void main(String[] args)throws Exception{
  int count=0;
  for(int id:new int[]{HUEY_HEAD,HUEY_HEAD_INVULNERABLE,HUEY_HEAD_ENRAGED,HUEY_TAIL,HUEY_BODY_PART})
  for(int order=0;order<4;order++){
   start();name=null;npcID=id;level=0;
   hit(false,50);hit(true,0);
   if(s.live()!=null)throw new AssertionError("foreign");
   hit(true,25);
   if(!"Hueycoatl".equals(s.live().getEncounter())||s.live().getKills()!=0)throw new AssertionError("activation");
   plugin.onInteractingChanged(new InteractingChanged(local,target));
   gain(Skill.STRENGTH,519); gain(Skill.HITPOINTS,173);
   npcID=HUEY_HEAD_DEFEATED;
   if(order==0||order==2)chat("Your Hueycoatl kill count is: 393.");
   if(order==0){floor();award();}
   if(order==1){award();floor();}
   if(order==2){floor();s.service.tick(System.currentTimeMillis());award();}
   if(order==3)award();
   s.service.tick(System.currentTimeMillis());
   chat("Your Hueycoatl kill count is: 393.");
   if(s.live().getKills()!=1 || s.live().getValue()!=2270 || s.live().totalXp()!=692 || s.data().boss("Hueycoatl").kc()!=393 || s.live().getDrops().size()!=1)throw new AssertionError(id+" "+s.live());
   count++;
  }
  System.out.println(count+" Huey event replays passed");
 }
}
