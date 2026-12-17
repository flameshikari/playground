"""Start Bluetooth audio pairing on request."""

from homeassistant.components.button import ButtonEntity
from homeassistant.const import EntityCategory

from .entity import SoundbarEntity
from .protocol import Command


async def async_setup_entry(hass, entry, async_add_entities):
    async_add_entities([PairingButton(entry.runtime_data, "pairing")])


class PairingButton(SoundbarEntity, ButtonEntity):
    _attr_entity_category = EntityCategory.CONFIG
    _attr_icon = "mdi:bluetooth-connect"

    async def async_press(self):
        await self.coordinator.command(Command.PAIRING)
