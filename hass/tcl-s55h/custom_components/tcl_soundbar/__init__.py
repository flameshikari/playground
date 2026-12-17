"""Local Bluetooth control for TCL S55H soundbars."""

from homeassistant.const import Platform
from homeassistant.core import HomeAssistant

from .coordinator import SoundbarConfigEntry, SoundbarCoordinator

PLATFORMS = (
    Platform.MEDIA_PLAYER,
    Platform.NUMBER,
    Platform.SWITCH,
    Platform.SELECT,
    Platform.BUTTON,
)


async def async_setup_entry(hass: HomeAssistant, entry: SoundbarConfigEntry) -> bool:
    coordinator = SoundbarCoordinator(hass, entry)
    await coordinator.async_config_entry_first_refresh()
    entry.runtime_data = coordinator
    await hass.config_entries.async_forward_entry_setups(entry, PLATFORMS)
    return True


async def async_unload_entry(hass: HomeAssistant, entry: SoundbarConfigEntry) -> bool:
    return await hass.config_entries.async_unload_platforms(entry, PLATFORMS)
