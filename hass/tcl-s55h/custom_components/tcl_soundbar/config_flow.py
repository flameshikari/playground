"""Discover connectable S55H soundbars."""

try:
    import probatio as vol
except ImportError:  # Older Home Assistant versions use voluptuous.
    import voluptuous as vol

from homeassistant.components import bluetooth
from homeassistant.config_entries import ConfigFlow, ConfigFlowResult
from homeassistant.const import CONF_ADDRESS

from .const import DOMAIN, MODEL, NAME


class SoundbarConfigFlow(ConfigFlow, domain=DOMAIN):
    VERSION = 1

    async def async_step_bluetooth(
        self, discovery_info: bluetooth.BluetoothServiceInfoBleak
    ) -> ConfigFlowResult:
        if MODEL not in discovery_info.name.upper() or not discovery_info.connectable:
            return self.async_abort(reason="unsupported_device")
        await self.async_set_unique_id(discovery_info.address)
        self._abort_if_unique_id_configured()
        self.context["title_placeholders"] = {"name": NAME}
        return await self.async_step_confirm()

    async def async_step_confirm(self, user_input=None) -> ConfigFlowResult:
        if user_input is not None:
            return self._create_entry()
        return self.async_show_form(
            step_id="confirm",
            data_schema=vol.Schema({}),
            description_placeholders={"address": self.unique_id},
        )

    async def async_step_user(self, user_input=None) -> ConfigFlowResult:
        if user_input is not None:
            await self.async_set_unique_id(
                user_input[CONF_ADDRESS], raise_on_progress=False
            )
            self._abort_if_unique_id_configured()
            return self._create_entry()

        configured = self._async_current_ids()
        devices = {
            info.address: f"{info.name} ({info.address})"
            for info in bluetooth.async_discovered_service_info(
                self.hass, connectable=True
            )
            if MODEL in info.name.upper() and info.address not in configured
        }
        if not devices:
            return self.async_abort(reason="no_devices_found")
        return self.async_show_form(
            step_id="user",
            data_schema=vol.Schema({vol.Required(CONF_ADDRESS): vol.In(devices)}),
        )

    def _create_entry(self) -> ConfigFlowResult:
        return self.async_create_entry(title=NAME, data={CONF_ADDRESS: self.unique_id})
