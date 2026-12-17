# /// script
# dependencies = ["hidapi==0.16.0"]
# ///
"""Windows control panel for the Cube Pocket Keyboard BLE receiver."""
import collections
import struct
import sys
import time
import zlib
from contextlib import contextmanager
import hid

POWER = ("Авто", "0 дБм", "+4 дБм", "+8 дБм")


@contextmanager
def receiver():
    devices = [d for d in hid.enumerate(0xcafe, 0xbaf2)
               if (d["usage_page"], d["usage"]) == (0xff00, 32)
               and d["product_string"] == "HID Remapper Bluetooth"]
    if len(devices) != 1:
        raise OSError("Подключите один донгл Cube")
    dev = hid.device()
    dev.open_path(devices[0]["path"])
    try:
        yield dev
    finally:
        dev.close()


def command(dev, op, payload=b""):
    pkt = struct.pack("<BBB26s", 100, 18, op, payload)
    if dev.send_feature_report(pkt + struct.pack("<I", zlib.crc32(pkt[1:]))) != 33:
        raise OSError("Не удалось отправить команду")


def page(dev, number, choice=0):
    command(dev, 126, b"BLK1" + bytes([number, choice]))
    for delay in (.004, .008, .016, .032, .064, .128):
        time.sleep(delay)
        buf = bytes(dev.get_feature_report(100, 33))
        if len(buf) > 1:
            if len(buf) == 33 and buf[:5] == b"dBLK1" and zlib.crc32(buf[1:29]) == int.from_bytes(buf[29:], "little"):
                return buf[5:29]
            break
    raise OSError("Проверьте прошивку и закройте конфигуратор")


def read_status(dev):
    state = struct.unpack("<HHhHIIII", page(dev, 0))
    metrics = [struct.unpack("<6i", page(dev, n)) for n in range(90, 95)]
    if metrics[1] == metrics[2] == metrics[3] == metrics[4]:
        raise OSError("Нужна прошивка blkeyboard_link.uf2")
    return (state, *metrics)


def show():
    import tkinter as tk
    from tkinter import messagebox, ttk
    root = tk.Tk()
    root.title("Cube Link")
    root.configure(bg="#f1f5f9")
    root.resizable(False, False)
    root.option_add("*Font", "{Segoe UI} 10")
    ink, gray, teal = "#102b42", "#506579", "#087b73"
    wrap = tk.Frame(root, bg="#f1f5f9", padx=22, pady=18)
    wrap.pack()

    def label(parent, text, size, color, bold=False):
        return tk.Label(parent, text=text, bg=parent["bg"], fg=color,
                        font=("Segoe UI",size,"bold" if bold else "normal"), anchor="w")

    label(wrap,"Cube Link",20,ink,True).pack(fill="x")
    status = label(wrap,"Поиск донгла…",11,teal,True)
    status.pack(fill="x",pady=(0,12))
    values = []
    cards = tk.Frame(wrap,bg=wrap["bg"])
    cards.pack(fill="x")
    for i, title in enumerate(("Сигнал BLE","Мощность TX","Заряд Cube","Интервал")):
        card = tk.Frame(cards,bg="white",padx=10,pady=8)
        card.grid(row=0,column=i,sticky="ew",padx=(0,4))
        cards.columnconfigure(i,weight=1,uniform="cards")
        label(card,title,9,gray).pack(fill="x")
        v = label(card,"—",13,ink,True)
        v.pack(fill="x")
        values.append(v)
    graph = tk.Canvas(wrap,width=544,height=126,highlightthickness=0,bg="#102b42")
    graph.pack(fill="x",pady=(10,0))
    label(wrap,"Сигнал за последние 2 минуты, дБм",9,gray).pack(fill="x")
    history = collections.deque(maxlen=60)
    details = label(wrap,"",10,ink)
    details.configure(height=5,justify="left")
    details.pack(fill="x",pady=6)
    row = tk.Frame(wrap,bg=wrap["bg"])
    row.pack(fill="x")
    label(row,"Мощность до перезагрузки",10,gray).pack(side="left")
    combo = ttk.Combobox(row,values=POWER,state="readonly",width=11)
    combo.pack(side="right")
    notice = label(wrap,"",9,teal)
    notice.pack(side="bottom",fill="x",pady=(6,0))
    buttons = tk.Frame(wrap,bg=wrap["bg"])
    buttons.pack(fill="x",pady=(12,0))

    def action(op):
        prompts = {
            13: "Удалить все сопряжения только на донгле? Затем потребуется Fn+C.",
            1: "Перевести донгл в режим обновления? Ввод остановится. Скопируйте UF2 на диск платы или переподключите её для выхода.",
        }
        if op in prompts and not messagebox.askyesno("Cube Link", prompts[op]):
            return
        try:
            with receiver() as d:
                read_status(d)
                if op == 94:
                    page(d, 94, combo.current()+1)
                else:
                    command(d,op)
            notice.config(text={94:"Режим выбран",1:"Ожидайте диск UF2",12:"Нажмите Fn+C на клавиатуре",13:"Сопряжения удалены"}[op])
        except OSError as e:
            notice.config(text=str(e))

    combo.bind("<<ComboboxSelected>>",lambda _:action(94))
    for title, op in (("Добавить устройство",12),("Забыть все пары",13),("Режим UF2",1)):
        ttk.Button(buttons,text=title,command=lambda code=op:action(code)).pack(side="left",padx=(0,8))
    def plot():
        graph.delete("all")
        width = max(graph.winfo_width(),544)
        for val in (40,65,90):
            y=12+(val-40)*2
            graph.create_text(20,y,text=f"−{val}",fill="#d0dfec",font=("Segoe UI",9))
            graph.create_line(42,y,width-8,y,fill="#29475e")
        prev=None
        for i,v in enumerate(reversed(history)):
            if v is None:
                prev=None
                continue
            x=width-10-i*(width-54)/59
            y=max(5,min(121,12+(-v-40)*2))
            if prev:
                graph.create_line(*prev,x,y,fill="#50e0c3",width=2)
            else:
                graph.create_oval(x-3,y-3,x+3,y+3,fill="#50e0c3",outline="")
            prev=(x,y)

    def poll():
        signal=None
        try:
            with receiver() as d:
                st,ptp,link,quality,stats,policy=read_status(d)
            rssi,tx,bat,interval,latency,timeout=link
            good,bad,nak,_,dropped,peak=quality
            losses,reason,setup,retries,qos,txerr=stats
            mode,boot,idx=policy[:3]
            online=idx>=0
            status.config(text=("Cube Pocket Keyboard   •   На связи" if online else
                                "Донгл подключён   •   Ожидание клавиатуры"),fg=teal if online else gray)
            if online and rssi != 127:
                signal=rssi
            for widget,text in zip(values,(
                f"{signal} дБм" if signal is not None else "—",
                f"{tx} дБм" if tx != 127 else "—",
                f"{bat} %" if bat >= 0 else "—",
                f"{interval/1000:g} мс" if interval else "—")):
                widget.config(text=text if online else "—")
            if mode in range(4) and combo.current()!=mode:
                combo.current(mode)
            radio=(f"Пакеты с верной CRC  {good}     Ошибки CRC  {bad}     NAK  {nak}"
                   if not qos else f"Статистика радио недоступна ({qos})")
            details.config(text="\n".join([
                radio,
                f"Пик очереди  {peak}/64     Пропущено  {dropped}     Ошибки USB тачпада  {ptp[3]}",
                f"Разрывы и сбои  {losses}     Последний код  0x{reason:02X}     Повторы настройки  {retries}",
                f"Настройка HID  {setup} мс     Тайм-аут  {timeout} мс     BLE latency  {latency}",
                f"{'Boot Keyboard' if boot else 'USB HID'}     PTP  {ptp[0]&255}     Кадры  {ptp[2]}     События BLE  {st[-1]}" +
                (f"    Ошибка TX  {txerr}" if txerr else "")]))
        except (OSError,ValueError) as e:
            status.config(text=str(e),fg=gray)
            for w in values: w.config(text="—")
            details.config(text="")
        history.append(signal)
        plot()
        root.after(1940,poll)
    poll()
    if "--smoke" in sys.argv:
        root.after(500,root.destroy)
    root.mainloop()


if __name__ == "__main__":
    if "--status" in sys.argv:
        with receiver() as dev:
            print(read_status(dev))
    else:
        show()
