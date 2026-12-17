"""Common device identity for soundbar entities."""

from homeassistant.exceptions import ServiceValidationError
from homeassistant.helpers.device_registry import CONNECTION_BLUETOOTH, DeviceInfo
from homeassistant.helpers.update_coordinator import CoordinatorEntity

from .const import DOMAIN, MODEL, NAME
from .coordinator import SoundbarCoordinator
from .protocol import Command


class SoundbarEntity(CoordinatorEntity[SoundbarCoordinator]):
    _attr_has_entity_name = True

    def __init__(self, coordinator: SoundbarCoordinator, key: str) -> None:
        super().__init__(coordinator)
        address = coordinator.address
        self._attr_unique_id = f"{address}_{key}"
        self._attr_translation_key = key
        self._attr_device_info = DeviceInfo(
            identifiers={(DOMAIN, address)},
            connections={(CONNECTION_BLUETOOTH, address)},
            manufacturer="TCL",
            model=MODEL,
            name=NAME,
            sw_version=coordinator.data.get("version"),
        )

    async def async_select_named_option(
        self, command: Command, choices: dict[int, str], selected: str
    ) -> None:
        for code, name in choices.items():
            if name == selected:
                await self.coordinator.command(command, code)
                return
        raise ServiceValidationError(f"Unknown soundbar option: {selected}")
