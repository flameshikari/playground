"""Return an Alice utterance to the Android TV request that opened the dialog."""
from homeassistant.util.async_ import run_callback_threadsafe


def handler(event, context):
    session = (event.get("state") or {}).get("session") or {}
    tag = session.get("dialog")
    text = event.get("request", {}).get("original_utterance", "")
    if not isinstance(tag, str) or not isinstance(text, str):
        answer = "Откройте голосовой поиск на приставке."
    else:
        hass = context["hass"]
        accepted = run_callback_threadsafe(
            hass.loop, hass.data["atv_alice_voice_input"].accept_reply, tag, text
        ).result(timeout=2)
        if not accepted or not text.strip():
            return {"version": "1.0", "response": {"text": " ", "tts": "sil <[100]>", "end_session": True}}
        answer = "Принято."
    return {"version": "1.0", "response": {"text": answer, "end_session": True}}
