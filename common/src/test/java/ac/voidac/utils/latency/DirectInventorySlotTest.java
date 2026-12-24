package ac.voidac.utils.latency;

import ac.voidac.utils.inventory.Inventory;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DirectInventorySlotTest {
    @Test
    void mapsPlayerInventoryIndicesToMenuSlots() {
        assertEquals(Inventory.HOTBAR_OFFSET, CompensatedInventory.mapDirectInventorySlot(0));
        assertEquals(Inventory.HOTBAR_OFFSET + 8, CompensatedInventory.mapDirectInventorySlot(8));
        assertEquals(9, CompensatedInventory.mapDirectInventorySlot(9));
        assertEquals(35, CompensatedInventory.mapDirectInventorySlot(35));
        assertEquals(Inventory.SLOT_BOOTS, CompensatedInventory.mapDirectInventorySlot(36));
        assertEquals(Inventory.SLOT_HELMET, CompensatedInventory.mapDirectInventorySlot(39));
        assertEquals(Inventory.SLOT_OFFHAND, CompensatedInventory.mapDirectInventorySlot(40));
    }

    @Test
    void ignoresSlotsOutsideTheInventory() {
        assertEquals(-1, CompensatedInventory.mapDirectInventorySlot(-1));
        assertEquals(-1, CompensatedInventory.mapDirectInventorySlot(41));
    }
}
