package com.feralenterprises.trashpanda;

import java.util.Map;
import java.lang.reflect.Proxy;
import net.runelite.api.Client;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.MenuAction;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.InterfaceID;
import com.feralenterprises.trashpanda.store.Records.Character;
import com.feralenterprises.trashpanda.ScenarioTest.Sim;

// Isolated QA only. Exercise the built adapter using simulated RuneLite callbacks.
public class MenuReplay {
 static Item[] inventory = new Item[28];
 static ItemContainer bag=(ItemContainer)Proxy.newProxyInstance(ItemContainer.class.getClassLoader(),new Class[]{ItemContainer.class},
 (o,m,a)->{
  switch(m.getName()){
   case "getItems": return inventory.clone();
   case "getItem": return inventory[(int)a[0]];
   case "size": return 28;
   case "count": return 2;
   default:throw new AssertionError(m);
  }
 });
 static Client client=(Client)Proxy.newProxyInstance(Client.class.getClassLoader(),new Class[]{Client.class},(o,m,a)->{
  if (m.getName().equals("getItemContainer") && a[0].equals(InventoryID.INV))return bag;
  throw new AssertionError(m);
 });
 static MenuOptionClicked click(String option, int slot, int item, int widget, MenuAction type) {
  return new MenuOptionClicked(null) {
   @Override public int getParam0(){ return slot; }
   @Override public int getParam1(){ return widget; }
   @Override public int getItemId(){return type==MenuAction.GROUND_ITEM_THIRD_OPTION?-1:item;}
   @Override public String getMenuOption(){return option;}
   @Override public int getId(){return item;}
   @Override public MenuAction getMenuAction(){return type;}
  };
 }
 static void inject(TrashPandaPlugin p, String name, Object value)throws Exception {
  var field=TrashPandaPlugin.class.getDeclaredField(name);field.setAccessible(true);field.set(p,value);
 }
 public static void main(String[] a)throws Exception{
  Sim s=new Sim(); s.now=System.currentTimeMillis();
  s.login(new Character(),Map.of("Magic",1000),Map.of(560,800L,385,2L,1351,1L));
  s.service.npcTarget(494,"Kraken",s.now);
  var plugin=new TrashPandaPlugin();inject(plugin,"service",s.service); inject(plugin,"client",client);
  inventory[0]=new Item(560,800);inventory[2]=inventory[3]=new Item(385,1);inventory[27]=new Item(1351,1);
  int wid=InterfaceID.Inventory.ITEMS;
  plugin.onMenuOptionClicked(click("Drop",0,560,wid,MenuAction.CC_OP_LOW_PRIORITY));
  plugin.onMenuOptionClicked(click("<col=00ffff>Drop</col>",27,-1,wid,MenuAction.CC_OP));
  plugin.onMenuOptionClicked(click("Eat",2,385,wid,MenuAction.CC_OP));
  inventory[0]=inventory[2]=inventory[27]=new Item(-1,0);
  plugin.onItemContainerChanged(new ItemContainerChanged(InventoryID.INV,bag));
  if (s.live().getCost()!=900L)throw new AssertionError(s.live().getUsed());
  plugin.onMenuOptionClicked(click("Take",5,385,6,MenuAction.GROUND_ITEM_THIRD_OPTION));
  inventory[25]=new Item(385,1);
  plugin.onItemContainerChanged(new ItemContainerChanged(InventoryID.INV,bag));
  if (s.live().getCost()!=900L)throw new AssertionError(s.live().getUsed());
  var ignored=click("Drop",25,385,wid,MenuAction.CC_OP);ignored.consume();plugin.onMenuOptionClicked(ignored);
  plugin.onMenuOptionClicked(click("Drop",3,560,wid,MenuAction.CC_OP));
  plugin.onMenuOptionClicked(click("Drop",3,385,123,MenuAction.CC_OP));
  inventory[25]=inventory[3]=new Item(-1,0);
  plugin.onItemContainerChanged(new ItemContainerChanged(InventoryID.INV,bag));
  if (s.live().getCost()!=2700L)throw new AssertionError(s.live().getUsed());
  System.out.println("PASS RuneLite menu, drop/shift action variants, stack, last slot, missing ID, eat, ground Take, canceled, stale ID and non-inventory actions");
  for (int group : new int[]{InterfaceID.MISC_BOTH_MANAGE,InterfaceID.MISC_COLLECTION,InterfaceID.DECANT,
    InterfaceID.BANKMAIN,InterfaceID.BANK_DEPOSITBOX,InterfaceID.SHARED_BANK,InterfaceID.BANK_DEPOSIT_IMP,
    InterfaceID.SHOPMAIN,InterfaceID.GE_OFFERS,InterfaceID.GE_COLLECT,InterfaceID.TRADEMAIN,
    InterfaceID.TRADECONFIRM,InterfaceID.SEED_VAULT,InterfaceID.SEED_VAULT_DEPOSIT,
    InterfaceID.FARMING_TOOLS,InterfaceID.TACKLE_BOX_MAIN,InterfaceID.POH_COSTUMES,
    InterfaceID.PREPOT_DEVICE,InterfaceID.WILDERNESS_LOOTINGBAG}) {
   Sim x=new Sim();x.now=System.currentTimeMillis();
   x.login(new Character(),Map.of("Herblore",1000),Map.of(140,4L));x.gain("Herblore",100);
   inject(plugin,"service",x.service);
   var w=new net.runelite.api.events.WidgetLoaded();w.setGroupId(group);plugin.onWidgetLoaded(w);
   inventory=new Item[28];inventory[0]=new Item(2435,3);inventory[1]=new Item(230,1);
   plugin.onItemContainerChanged(new ItemContainerChanged(InventoryID.INV,bag));
   plugin.onWidgetClosed(new net.runelite.api.events.WidgetClosed(group,0,true));
   if(x.live().getCost()!=0 || x.live().getValue()!=0 || !x.live().getItems().isEmpty())throw new AssertionError("transfer "+group);
  }
  Sim x=new Sim();x.now=System.currentTimeMillis();
  x.login(new Character(),Map.of("Mining",1000),Map.of());x.gain("Mining",600);
  inject(plugin,"service",x.service);
  plugin.onItemContainerChanged(new ItemContainerChanged(InventoryID.MISC_RESOURCES_COLLECTED,bag));
  inventory=new Item[28]; inventory[6]=new Item(453,800);
  plugin.onItemContainerChanged(new ItemContainerChanged(InventoryID.INV,bag));
  if(x.live().getValue()!=0 || !x.service.tracker().paused() || x.live().totalXp()!=600)throw new AssertionError("Kingdom container");
  System.out.println("PASS 19 widget open, inventory and close paths, plus the separate Kingdom resource container");
 }
}
