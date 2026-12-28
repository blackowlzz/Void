package ac.voidac.utils.latency;

import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.player.Equipment;
import com.github.retrooper.packetevents.protocol.player.EquipmentSlot;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnLivingEntity;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class AntiEspManagerTest {

    @Test
    void supportsLegacyLivingEntitySpawnPackets() throws NoSuchMethodException {
        AntiEspManager.class.getDeclaredMethod(
                "handleSpawn",
                PacketSendEvent.class,
                WrapperPlayServerSpawnLivingEntity.class
        );
    }

    @Test
    void partialMetadataUpdatesKeepTheOtherIndexes() {
        List<EntityData<?>> known = List.of(new EntityData<>(0, null, "flags"), new EntityData<>(2, null, "name"));
        List<EntityData<?>> update = List.of(new EntityData<>(0, null, "burning"), new EntityData<>(16, null, "baby"));

        Map<Integer, Object> merged = new HashMap<>();
        for (EntityData<?> data : AntiEspManager.mergeMetadata(known, update)) merged.put(data.getIndex(), data.getValue());

        assertEquals(Map.of(0, "burning", 2, "name", 16, "baby"), merged);
    }

    @Test
    void partialEquipmentUpdatesKeepTheOtherSlots() {
        Equipment helmet = new Equipment(EquipmentSlot.HELMET, null);
        Equipment boots = new Equipment(EquipmentSlot.BOOTS, null);
        Equipment newBoots = new Equipment(EquipmentSlot.BOOTS, null);

        List<Equipment> merged = AntiEspManager.mergeEquipment(List.of(helmet, boots), List.of(newBoots));

        assertEquals(2, merged.size());
        assertSame(helmet, merged.get(0));
        assertSame(newBoots, merged.get(1));
    }
}
