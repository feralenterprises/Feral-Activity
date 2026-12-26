package com.feralenterprises.trashpanda;
import java.util.*;
import net.runelite.api.*;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.*;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.client.events.NpcLootReceived;
import net.runelite.client.game.ItemStack;
import static com.feralenterprises.trashpanda.CallbackReplay.*;
public class ExtraReplay {
 public static void main(String[] args)throws Exception{
  int checked = 0;
  try (Scanner sc = new Scanner(Objects.requireNonNull(ExtraReplay.class.getResourceAsStream("/signals.tsv")), "UTF-8")) {
  while(sc.hasNextLine()) {
   String line=sc.nextLine();String[] row=line.split("\t");
   int id=Integer.parseInt(row[3]);
   if(row[2].equals("tile")) {
    start();location=new WorldPoint(id,Integer.parseInt(row[4]),Integer.parseInt(row[5]));
    gain(Skill.AGILITY,0);if(s.live()!=null)throw new AssertionError(line);
    gain(Skill.AGILITY,50);if(s.live().getLaps()!=1)throw new AssertionError(line);
    location=new WorldPoint(3200,3200,0);
   }else if(row[2].equals("part")){
    start();npcID=id; name="Helper";level=1;
    plugin.onInteractingChanged(new InteractingChanged(local,target));
    gain(Skill.MAGIC,25);
    plugin.onNpcLootReceived(new NpcLootReceived(target,List.of(new ItemStack(995,24))));
    if(!row[0].equals(s.live().getEncounter()) || s.live().getKills()!=0||s.live().getValue()!=24)throw new AssertionError(line);
   }else{
    Object[] r={row[0],row[1],row[2],id,""};
    test(r,false);test(r,true);
   }
   checked++;
  }
  }
  if (checked != 199) throw new AssertionError("Expected 199 signals, received " + checked);
  for(Object[] r:RegistrationTest.entries()){
   test(r,false);var before=s.live();
   for(int id:new int[]{InterfaceID.MISC_COLLECTION,InterfaceID.DECANT,InterfaceID.BANKMAIN,InterfaceID.TRADEMAIN}){
    var w=new WidgetLoaded();w.setGroupId(id);plugin.onWidgetLoaded(w);
    inv=new Item[]{new Item(200,141),new Item(3030,32),new Item(995,151300)};
    plugin.onItemContainerChanged(new ItemContainerChanged(net.runelite.api.gameval.InventoryID.INV,bag));
    plugin.onWidgetClosed(new WidgetClosed(id,-1,true));
    if(!before.getItems().equals(s.live().getItems()) || !before.getUsed().equals(s.live().getUsed())
        || s.live().getValue()!=before.getValue()||s.live().getCost()!=before.getCost())throw new AssertionError(Arrays.toString(r));
    inv=new Item[0];
    plugin.onItemContainerChanged(new ItemContainerChanged(net.runelite.api.gameval.InventoryID.INV,bag));
   }
   
  }
 }
}
