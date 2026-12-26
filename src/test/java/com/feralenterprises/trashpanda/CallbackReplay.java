package com.feralenterprises.trashpanda;

import java.lang.reflect.Proxy;
import java.util.*;
import net.runelite.api.*;
import net.runelite.api.events.*;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.client.game.ItemStack;
import net.runelite.client.events.NpcLootReceived;
import net.runelite.client.plugins.loottracker.LootReceived;
import net.runelite.http.api.loottracker.LootRecordType;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.ScenarioTest.Sim;

// Private local harness only. RuneLite owns the client, actors and events in a live game.
public final class CallbackReplay {
 static net.runelite.api.coords.WorldPoint location=new net.runelite.api.coords.WorldPoint(3200,3200,0);
 static int animation;
 static int npcID;
 static String name;
 static int level;
 static Item[] inv;
 static <T> T fake(Class<T> c,java.util.function.BiFunction<String,Object[],Object> f){
  return c.cast(Proxy.newProxyInstance(c.getClassLoader(),new Class[]{c},(o,m,a)->f.apply(m.getName(),a)));
 }
 static Player local=fake(Player.class,(m,a)->{
  switch(m){
   case "getAnimation":return animation;
   case "getInteracting":return null;
   case "getWorldLocation":return location;
   default:throw new AssertionError(m);
  }
 });
 static NPC target=fake(NPC.class,(m,a)->{
  switch(m){
   case "getId":return npcID;
   case "getName":return name;
   case "getCombatLevel":return level;
   case "isDead":return false;
   case "getAnimation":return animation;
   default:throw new AssertionError(m);
  }
 });
 static ItemContainer bag=fake(ItemContainer.class,(m,a)->{
  if(m.equals("getItems"))return inv;
  throw new AssertionError(m);
 });
 static Client client=fake(Client.class,(m,a)->{
  switch(m) {
   case "getRealSkillLevel":return 50;
   case "getSkillExperience":return 101333;
   case "getVarpValue":case "getVarbitValue":return 0;
   case "getLocalPlayer":return local;
   case "getWidget":return null;
   case "getItemContainer":return bag;
   case "getGameState":return GameState.LOGGED_IN;
   default:throw new AssertionError(m);
  }
 });
 static TrashPandaPlugin plugin;
 static Sim s;
 static void start()throws Exception{
  inv=new Item[0];
  s=new Sim();s.now=System.currentTimeMillis();
  s.login(new Character(),Map.of(),Map.of());
  plugin=new TrashPandaPlugin(); MenuReplay.inject(plugin,"service",s.service); MenuReplay.inject(plugin,"client",client);
  plugin.baseline(s.now);
  if(s.live()!=null)throw new AssertionError("login generated activity");
 }
 static void gain(Skill skill,int delta) {
  plugin.onStatChanged(new StatChanged(skill,101333+delta,50,50));
 }
 static void chat(String text) {
  var c=new ChatMessage();c.setType(ChatMessageType.GAMEMESSAGE);c.setMessage(text);plugin.onChatMessage(c);
 }
 static void test(Object[] r,boolean switched)throws Exception{
  start();
  String label=(String)r[0],type=(String)r[2];
  Skill skill=Arrays.stream(Skill.values()).filter(x->x.getName().equals(r[1])).findFirst().orElseThrow();
  int id=(int)r[3];name=(String)r[4];npcID=id;level=101;
  if(switched)gain(skill!=Skill.WOODCUTTING?Skill.WOODCUTTING:Skill.MINING,50);
  switch(type) {
   case "boss":case "target":plugin.onInteractingChanged(new InteractingChanged(local,target));break;
   case "screen":var w=new WidgetLoaded();w.setGroupId(id);plugin.onWidgetLoaded(w);break;
   case "progress":var v=new VarbitChanged();v.setVarbitId(id);v.setVarpId(-1);v.setValue(1);plugin.onVarbitChanged(v);break;
   case "item":inv=new Item[]{new Item(id,1)};plugin.onItemContainerChanged(new ItemContainerChanged(net.runelite.api.gameval.InventoryID.INV,bag));break;
   case "animation":
    animation=id;var e=new AnimationChanged();e.setActor(target);plugin.onAnimationChanged(e);
    if(!switched&&s.live()!=null)throw new AssertionError("other actor");
    e.setActor(local);plugin.onAnimationChanged(e);break;
   case "object":plugin.onMenuOptionClicked(MenuReplay.click("Cross",0,id,0,MenuAction.GAME_OBJECT_FIRST_OPTION));break;
   case "skill":break;
   default:throw new AssertionError(type);
  }
  int reps=switched&&type.equals("skill")?3:1;
  for(int n=1;n<=reps;n++)gain(skill,25*n);
  new RegistrationTest(label,skill.getName(),type,id,name).check(s.live(),25L*reps);
  if(type.equals("boss")){
   var items=List.of(new ItemStack(995,101));
   boolean chest=label.equals("Barrows")||label.endsWith(" Moon");
   String base=label.equals("Barrows")?"Barrows chest":label+" kill";
   String msg="Your "+base+" count is: <col=ff0000>1,000</col>.";
   if(switched||chest)chat(msg);
   if(!chest) {
    plugin.onNpcLootReceived(new NpcLootReceived(target,items));
    plugin.onLootReceived(new LootReceived(name,level,LootRecordType.NPC,items,1,null));
   }else plugin.onLootReceived(new LootReceived(label.endsWith(" Moon")?"Lunar Chest":"Barrows",-1,LootRecordType.EVENT,items,1,null));
   chat(msg);
   s.service.tick(System.currentTimeMillis());
   if(s.live().getKills()!=1||s.data().boss(label).getTrackedKills()!=1||s.live().getValue()!=101||s.data().boss(label).getGameKc()!=1000)
    throw new AssertionError(label+" "+s.live().getKills()+" "+s.live().getValue());
  }
 }
 public static void main(String[] args)throws Exception {
  if (RegistrationTest.entries().size() != 124) throw new AssertionError("Check the activity registry");
  for(var row:RegistrationTest.entries()) {
   test(row,false);test(row,true);
  }
  start();name="Bob";level=0;npcID=42;plugin.onInteractingChanged(new InteractingChanged(local,target));gain(Skill.MAGIC,15);
  if(!"skill:Magic".equals(s.live().getKey()))throw new AssertionError("passive target");
  System.out.println("PASS neutral NPC");
 }
}
