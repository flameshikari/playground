"""Soundbar inputs, sound modes, and saved AI Sonic calibrations."""

from homeassistant.components.select import SelectEntity
from homeassistant.exceptions import ServiceValidationError

from .coordinator import SoundbarCoordinator
from .entity import SoundbarEntity
from .protocol import MODES, PROFILES, SOURCES, Command


async def async_setup_entry(hass, entry, async_add_entities):
    coordinator = entry.runtime_data
    async_add_entities(
        [
            SoundbarProfile(coordinator, "profile"),
            SoundbarSelect(coordinator, Command.SOURCE, SOURCES),
            SoundbarSelect(coordinator, Command.EQ, MODES),
        ]
    )


class SoundbarSelect(SoundbarEntity, SelectEntity):
    def __init__(
        self,
        coordinator: SoundbarCoordinator,
        command: Command,
        choices: dict[int, str],
    ) -> None:
        super().__init__(coordinator, command.name.lower())
        self._command = command
        self._choices = choices
        self._attr_options = list(choices.values())

    @property
    def current_option(self) -> str | None:
        return self._choices.get(self.coordinator.data.get(self._command.name.lower()))

    async def async_select_option(self, option: str) -> None:
        await self.async_select_named_option(self._command, self._choices, option)


class SoundbarProfile(SoundbarEntity, SelectEntity):
    @property
    def options(self) -> list[str]:
        slots = self.coordinator.data.get("slots", ())
        return [PROFILES[0], *(PROFILES[slot] for slot in slots)]

    @property
    def current_option(self) -> str | None:
        index = self.coordinator.data.get("profile")
        return PROFILES[index] if index is not None else None

    async def async_select_option(self, option: str):
        if option not in self.options:
            raise ServiceValidationError(
                f"Profile is not saved on this soundbar: {option}"
            )
        await self.coordinator.command(Command.PROFILE, PROFILES.index(option))
