"""Desktop Bluetooth controller for deep.n cubes."""

import asyncio
import json
import math
import os
import re
import struct
import tempfile
import time
import tkinter as tk
from datetime import datetime, timedelta
from pathlib import Path
from tkinter import simpledialog, ttk

from bleak import BleakClient, BleakScanner
from bleak.backends.winrt.util import allow_sta
from bleak.exc import BleakError

from deep_probe import CubeState, DEEP_SERVICE, DEEP_STATE, parse_state, program_name


CONTROL = "98658f3a-e4e3-4ac4-8e14-b1b7ff024353"
MODEL = "00002a24-0000-1000-8000-00805f9b34fb"
FIRMWARE = "00002a26-0000-1000-8000-00805f9b34fb"
STORE = Path(os.environ["LOCALAPPDATA"]) / "DeepControl" / "programs.json"
BG, PANEL, INK, MUTED = "#111926", "#1e2c40", "#f0f4fb", "#bac6d8"
ACCENT, DARK = "#98d9cd", "#112822"
HOURS = (1, 2, 4, 6, 8, 9, 10, 12)
POWER_LEVELS = {"Минимальная": 0, "Средняя": 127, "Максимальная": 255}
# Horizontal positions are per mille of the session, vertical values are Hz.
PROFILES = {
    1: ((0, 32), (40, 1), (700, 1), (701, 2), (830, 2), (1000, 40)),
    10: ((0, 32), (40, 1), (500, 1), (501, 2), (960, 2), (1000, 40)),
}
IO_ERRORS = (BleakError, OSError, TimeoutError, ValueError)


def seconds_until_wake(clock: str, now: datetime) -> int:
    if not re.fullmatch(r"(?:[01]?[0-9]|2[0-3]):[0-5][0-9]", clock.strip()):
        raise ValueError("Введите время подъёма в формате ЧЧ:ММ.")
    hour, minute = map(int, clock.split(":"))
    end = now.replace(hour=hour, minute=minute, second=0, microsecond=0)
    if end <= now:
        end += timedelta(days=1)
    seconds = math.ceil(end.timestamp() - now.timestamp())
    if not 3600 <= seconds <= 86400:
        raise ValueError("До подъёма должно оставаться от 1 до 24 часов.")
    return seconds


def profile_frequency(points, progress: float) -> float:
    position = min(1.0, max(0.0, progress)) * 1000
    for (start, low), (end, high) in zip(points, points[1:]):
        if position <= end:
            return low + (high - low) * (position - start) / (end - start)
    return points[-1][1]


def load_programs(address: str) -> list[int]:
    try:
        values = json.loads(STORE.read_text(encoding="utf-8"))[address]
        return sorted({n for n in values if type(n) is int and 0 <= n <= 255})
    except (OSError, KeyError, ValueError, TypeError):
        return []


def save_programs(address: str, programs: list[int]) -> None:
    STORE.parent.mkdir(parents=True, exist_ok=True)
    try:
        by_device = json.loads(STORE.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        by_device = {}
    if not isinstance(by_device, dict):
        by_device = {}
    by_device[address] = programs
    with tempfile.NamedTemporaryFile(mode="w", encoding="utf-8", dir=STORE.parent, delete=False) as f:
        temp = Path(f.name)
        json.dump(by_device, f)
    try:
        temp.replace(STORE)
    finally:
        temp.unlink(missing_ok=True)


async def read_state(client: BleakClient) -> CubeState:
    data = await asyncio.wait_for(client.read_gatt_char(DEEP_STATE, use_cached=False), 6)
    return parse_state(data)


async def send_command(client: BleakClient, program: int | None, seconds: int, power: int = 127) -> CubeState:
    # Layout of the play/stop packets in the official Android widget.
    before = await read_state(client)
    if program is None:
        if not before.running:
            return before
        packet = bytes.fromhex("3c 00 00 00 00 00 00 00")
    else:
        if before.running:
            raise ValueError("Уже идёт программа. Сначала остановите её.")
        if not 3600 <= seconds <= 86400 or not 0 <= program <= 255 or power not in POWER_LEVELS.values():
            raise ValueError("Проверьте параметры запуска.")
        side = 2 if program == 10 else 1
        packet = struct.pack("<BBBBI", 0x1A, program, power, side, seconds)

    await asyncio.wait_for(client.write_gatt_char(CONTROL, packet, response=True), 6)
    for delay in (0.25, 0.5, 1.0, 1.5, 2.0):
        await asyncio.sleep(delay)
        state = await read_state(client)
        if program is None and not state.running:
            return state
        if program is not None and state.running and not state.paused and state.program == program and state.power == power:
            return state
    raise ValueError("Кубик не подтвердил команду. Проверьте текущее состояние.")


class Controller:
    def __init__(self, root: tk.Tk, address: str):
        self.address = address
        self.root = root
        self.closing = False
        self.session = None
        self.online = False
        self.pending = False
        self.state = None
        self.pc_session = None
        self.requests = asyncio.Queue(maxsize=1)
        self.programs = load_programs(address)
        self.status = tk.StringVar(value="Отключено")
        self.activity = tk.StringVar(value="Нет связи")
        self.detail = tk.StringVar(value="—")
        self.note = tk.StringVar()
        self.selected = tk.StringVar()
        self.hours = tk.StringVar(value="1")
        self.timing = tk.StringVar(value="Длительность, ч")
        self.wake = tk.StringVar(value="07:30")
        self.power = tk.StringVar(value="Средняя")

        root.title("Deep Control")
        root.configure(bg=BG)
        root.geometry("570x605")
        root.minsize(530, 595)
        root.protocol("WM_DELETE_WINDOW", self.close)
        body = tk.Frame(root, bg=BG, padx=26, pady=20)
        body.pack(fill="both", expand=True)
        head = tk.Frame(body, bg=BG)
        head.pack(fill="x")
        self.label(head, "deep.n", 24, bold=True).pack(side="left")
        self.connect = self.button(head, "Подключить", self.toggle_connection)
        self.connect.pack(side="right")
        self.label(body, self.status, 11, fg=MUTED).pack(anchor="w", pady=(1, 15))
        panel = tk.Frame(body, bg=PANEL, padx=18, pady=12)
        panel.pack(fill="x")
        self.label(panel, "Состояние кубика", 10, fg=MUTED).pack(anchor="w")
        self.label(panel, self.activity, 20, bold=True).pack(anchor="w")
        self.label(panel, self.detail, 11, fg=MUTED).pack(anchor="w")
        form = tk.Frame(body, bg=BG)
        form.pack(fill="x", pady=(17, 0))
        form.columnconfigure(0, weight=1)
        self.label(form, "Программа", 11).grid(row=0, column=0, sticky="w")
        self.when = ttk.Combobox(form, state="readonly", textvariable=self.timing,
                                 values=("Длительность, ч", "Ко времени подъёма"), width=20)
        self.when.grid(row=0, column=1, sticky="ew")
        self.when.bind("<<ComboboxSelected>>", lambda _: self.controls())
        self.picker = ttk.Combobox(form, state="readonly", textvariable=self.selected)
        self.picker.grid(row=1, column=0, sticky="ew", padx=(0, 14), pady=(4, 0))
        self.length = ttk.Combobox(form, state="readonly", textvariable=self.hours, values=HOURS, width=15)
        self.length.grid(row=1, column=1, sticky="ew", pady=(4, 0))
        self.clock_input = ttk.Entry(form, textvariable=self.wake, width=15)
        self.clock_input.grid(row=1, column=1, sticky="ew", pady=(4, 0))
        self.label(form, "Интенсивность при запуске", 11).grid(row=2, column=0, sticky="w", pady=(8, 0))
        self.level = ttk.Combobox(form, state="readonly", textvariable=self.power, values=list(POWER_LEVELS))
        self.level.grid(row=3, column=0, sticky="ew", padx=(0, 14), pady=(4, 0))
        actions = tk.Frame(body, bg=BG)
        actions.pack(fill="x", pady=(16, 8))
        self.start = self.button(actions, "Запустить", lambda: self.enqueue(True), primary=True)
        self.stop = self.button(actions, "Остановить", lambda: self.enqueue(False))
        self.start.pack(side="left", padx=(0, 10))
        self.stop.pack(side="left")
        self.chart = tk.Canvas(body, bg=PANEL, highlightthickness=0, height=119, width=200)
        self.chart.pack(fill="x", pady=(3, 5))
        self.chart.bind("<Configure>", lambda _: self.draw_chart())
        self.picker.bind("<<ComboboxSelected>>", lambda _: self.draw_chart())
        self.label(body, self.note, 11, fg=MUTED, wraplength=480).pack(anchor="w", fill="x")
        self.update_programs()
        self.controls()

    @staticmethod
    def label(parent, text, size, fg=INK, bold=False, **kwargs):
        attr = {"textvariable": text} if isinstance(text, tk.Variable) else {"text": text}
        return tk.Label(parent, bg=parent["bg"], fg=fg, anchor="w", justify="left",
                        font=("TkDefaultFont", size, "bold" if bold else "normal"), **attr, **kwargs)

    @staticmethod
    def button(parent, text, callback, primary=False):
        return tk.Button(parent, text=text, command=callback, bd=0, padx=16, pady=8,
                         bg=ACCENT if primary else PANEL, fg=DARK if primary else INK,
                         disabledforeground="#768390", activebackground="#c4ebe5",
                         activeforeground=DARK, font=("TkDefaultFont", 11))

    def close(self):
        self.closing = True
        if self.session:
            self.session.cancel()

    def update_programs(self):
        choices = [program_name(p) for p in self.programs]
        self.picker.configure(values=choices)
        if self.selected.get() not in choices:
            self.selected.set(choices[0] if choices else "")

    def controls(self):
        ready = self.online and self.state is not None and not self.pending
        active = self.state is not None and self.state.running
        selectable = ready and not active and bool(self.programs)
        self.picker.configure(state="readonly" if selectable else "disabled")
        self.length.configure(state="readonly" if selectable else "disabled")
        self.when.configure(state="readonly" if selectable else "disabled")
        self.clock_input.configure(state="normal" if selectable else "disabled")
        if self.timing.get() == "Ко времени подъёма":
            self.length.grid_remove()
            self.clock_input.grid()
        else:
            self.clock_input.grid_remove()
            self.length.grid()
        self.level.configure(state="readonly" if selectable else "disabled")
        self.start.configure(state="normal" if selectable else "disabled")
        self.stop.configure(state="normal" if ready and active else "disabled")

    def draw_chart(self):
        chart = self.chart
        chart.delete("all")
        index = self.picker.current()
        if index < 0:
            return
        program = self.programs[index]
        points = PROFILES.get(program)
        chart.create_text(10, 10, text=f"Профиль программы «{program_name(program)}»",
                          fill=INK, anchor="nw")
        if not points:
            chart.create_text(10, 46, text="Профиль частоты неизвестен", fill=MUTED, anchor="w")
            return
        left, right, top, bottom = 54, max(110, chart.winfo_width()-26), 37, 91
        for hz in (0, 20, 40):
            y = bottom - (bottom-top)*hz/40
            chart.create_line(left, y, right, y, fill="#34465c")
            chart.create_text(left-5, y, text=f"{hz} Гц", anchor="e", fill=MUTED)
        for percent in (0, 50, 100):
            x = left + (right-left)*percent/100
            chart.create_text(x, bottom+13, text=f"{percent} %", fill=MUTED)
        coords = [(left+(right-left)*p/1000, bottom-(bottom-top)*hz/40) for p, hz in points]
        chart.create_line(*coords, fill=ACCENT, width=2)
        if self.state and self.state.running and self.state.program == program:
            timing = self.session_timing(self.state)
            if timing:
                elapsed, total, source = timing
                progress = elapsed / total
                x = left + (right-left)*progress
                chart.create_line(x, top-3, x, bottom, fill="#f3c383", dash=(3, 2))
                hz = profile_frequency(points, progress)
                chart.create_text(right, 10, text=f"≈ {hz:.1f} Гц · {source}", fill="#f3c383", anchor="ne")

    def session_timing(self, state):
        if state.duration and state.elapsed is not None:
            percent = 100 * state.elapsed / state.duration
            if state.percent is None or abs(percent - state.percent) <= 1:
                return state.elapsed, state.duration, "по кубику"
        if self.pc_session and self.pc_session[0] == state.program:
            _, start, total = self.pc_session
            elapsed = int(time.monotonic() - start)
            if 0 <= elapsed < total:
                return elapsed, total, "по часам ПК"
        return None

    def render_state(self, state: CubeState):
        self.state = state
        if self.pc_session and (not state.running or state.paused or state.program != self.pc_session[0]):
            self.pc_session = None
        if state.running:
            title = program_name(state.program)
            self.activity.set(f"«{title}» на паузе" if state.paused else f"Идёт «{title}»")
            timing = self.session_timing(state)
            if timing is None:
                self.detail.set("Оставшееся время неизвестно")
            else:
                elapsed, total, source = timing
                minutes, seconds = divmod(total - elapsed, 60)
                self.detail.set(f"Осталось {minutes // 60} ч {minutes % 60:02} мин {seconds:02} с · {source}")
            if state.percent is not None:
                self.detail.set(f"{self.detail.get()}   ·   {state.percent} % по данным кубика")
            if state.program not in self.programs:
                self.programs = sorted([*self.programs, state.program])
                self.update_programs()
                try:
                    save_programs(self.address, self.programs)
                    self.note.set("Программа кубика сохранена для следующих запусков.")
                except OSError:
                    self.note.set("Программа доступна до закрытия окна. Не удалось сохранить список.")
            self.selected.set(title)
        else:
            self.activity.set("В ожидании")
            self.detail.set("Программа остановлена")
            if not self.programs:
                self.note.set("Включите привычную программу кнопкой кубика. Она появится в списке автоматически.")
        self.controls()
        self.draw_chart()

    def enqueue(self, start: bool):
        if not self.online or self.pending or self.state is None:
            return
        if start:
            index = self.picker.current()
            if self.state.running or not 0 <= index < len(self.programs):
                return
            program = self.programs[index]
            try:
                seconds = (seconds_until_wake(self.wake.get(), datetime.now())
                           if self.timing.get() == "Ко времени подъёма" else int(self.hours.get()) * 3600)
            except ValueError as exc:
                self.note.set(str(exc))
                return
        else:
            if not self.state.running:
                return
            program = None
            seconds = 0
        self.requests.put_nowait((program, seconds, POWER_LEVELS[self.power.get()]))
        self.pending = True
        self.note.set("Ожидаем подтверждения от кубика…")
        self.controls()

    def toggle_connection(self):
        if self.session is not None:
            self.connect.configure(state="disabled")
            self.session.cancel()
        else:
            self.session = asyncio.create_task(self.run_connection())

    async def run_connection(self):
        self.requests = asyncio.Queue(maxsize=1)
        self.connect.configure(text="Отменить")
        self.status.set("Поиск по Bluetooth…")
        self.note.set("")
        try:
            device = await BleakScanner.find_device_by_address(self.address, timeout=12)
            if device is None:
                raise ValueError("Кубик не найден. Проверьте питание и закройте Deep на телефоне.")
            self.status.set("Подключение…")
            async with BleakClient(device, timeout=18) as client:
                model = bytes(await asyncio.wait_for(client.read_gatt_char(MODEL), 6)).rstrip(b"\0")
                service = client.services.get_service(DEEP_SERVICE)
                if model != b"deep.n" or not service or not all(service.get_characteristic(c) for c in (CONTROL, DEEP_STATE)):
                    raise ValueError("Модель или сервис управления не совпали с deep.n.")
                version = bytes(await asyncio.wait_for(client.read_gatt_char(FIRMWARE), 6)).rstrip(b"\0")
                self.status.set("Bluetooth подключён   ·   ПО " + version.decode("ascii", "replace"))
                self.online = True
                self.connect.configure(text="Отключить")
                self.render_state(await read_state(client))
                while client.is_connected:
                    try:
                        program, seconds, power = await asyncio.wait_for(self.requests.get(), timeout=1.5)
                    except TimeoutError:
                        self.render_state(await read_state(client))
                        continue
                    try:
                        state = await send_command(client, program, seconds, power)
                    except ValueError as exc:
                        self.note.set(str(exc))
                        state = await read_state(client)
                    else:
                        if program is not None:
                            self.pc_session = (program, time.monotonic(), seconds)
                        self.note.set("Кубик подтвердил остановку." if program is None else "Кубик подтвердил запуск.")
                    self.pending = False
                    self.render_state(state)
                raise ValueError("Соединение с кубиком прервано.")
        except asyncio.CancelledError:
            self.note.set("")
        except IO_ERRORS as exc:
            self.note.set(str(exc) or "Кубик не ответил вовремя. Повторите подключение.")
        finally:
            self.online = self.pending = False
            self.pc_session = None
            self.state = self.session = None
            self.status.set("Отключено")
            self.activity.set("Нет связи")
            self.detail.set("—")
            self.connect.configure(text="Подключить", state="normal")
            self.controls()
            self.draw_chart()


async def main():
    root = tk.Tk()
    allow_sta()  # Tk pumps Windows messages on this same thread.
    root.withdraw()
    address = os.getenv("DEEP_CUBE_ADDRESS", "").strip().upper().replace("-", ":")
    while not re.fullmatch(r"(?:[0-9A-F]{2}:){5}[0-9A-F]{2}", address):
        value = simpledialog.askstring("Deep Control", "Bluetooth-адрес кубика (AA:BB:CC:DD:EE:FF)", parent=root)
        if value is None:
            root.destroy()
            return
        address = value.strip().upper().replace("-", ":")
    root.deiconify()
    app = Controller(root, address)
    app.toggle_connection()
    try:
        while not app.closing:
            root.update()
            await asyncio.sleep(0.025)
    finally:
        if app.session is not None:
            app.session.cancel()
            await asyncio.gather(app.session, return_exceptions=True)
        root.destroy()


if __name__ == "__main__":
    asyncio.run(main())
