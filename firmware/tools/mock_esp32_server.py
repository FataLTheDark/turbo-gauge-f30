"""
Mock ESP32 per testare la fluidita' dell'app senza hardware reale.

Apre una finestra con uno slider ("potenziometro" virtuale) che rappresenta
il boost in kPa, ed espone un server WebSocket sulla porta 80 che parla
esattamente il protocollo descritto in /docs/protocol.md (telemetria a
~20Hz, get_config/set_config). L'app Android puo' collegarsi a questo
server puntando all'IP del PC (impostabile nella schermata Impostazioni
dell'app) invece che all'IP del SoftAP dell'ESP32 reale.

Uso:
    pip install websockets
    python mock_esp32_server.py

Poi nell'app: Impostazioni > IP server > <ip-di-questo-pc>, e assicurati
che il telefono sia sulla stessa rete WiFi/LAN del PC.
"""

import asyncio
import json
import socket
import threading
import time
import tkinter as tk
from tkinter import ttk

import websockets

HOST = "0.0.0.0"
PORT = 80
TELEMETRY_HZ = 20

state_lock = threading.Lock()
state = {
    "boost_kpa": 0.0,
    "alarm_threshold_kpa": 140.0,
    "baseline_kpa": 101.3,
}

clients: set[websockets.WebSocketServerProtocol] = set()
main_loop: asyncio.AbstractEventLoop | None = None


def current_config_message() -> str:
    with state_lock:
        return json.dumps({
            "type": "config",
            "alarm_threshold_kpa": state["alarm_threshold_kpa"],
            "baseline_kpa": state["baseline_kpa"],
        })


async def broadcast(message: str) -> None:
    if not clients:
        return
    await asyncio.gather(
        *(c.send(message) for c in list(clients)), return_exceptions=True
    )


async def handler(websocket: websockets.WebSocketServerProtocol) -> None:
    clients.add(websocket)
    print(f"[+] Client connesso ({websocket.remote_address}), totale: {len(clients)}")
    try:
        await websocket.send(current_config_message())
        async for raw in websocket:
            try:
                data = json.loads(raw)
            except json.JSONDecodeError:
                continue
            cmd = data.get("cmd")
            if cmd == "get_config":
                await websocket.send(current_config_message())
            elif cmd == "set_config":
                # I campi non impostati dal client possono essere assenti O
                # presenti con valore null: in entrambi i casi vanno ignorati,
                # non convertiti a float (altrimenti float(None) va in crash
                # e la connessione cade senza nessun feedback lato app).
                with state_lock:
                    if data.get("alarm_threshold_kpa") is not None:
                        state["alarm_threshold_kpa"] = float(data["alarm_threshold_kpa"])
                    if data.get("baseline_kpa") is not None:
                        state["baseline_kpa"] = float(data["baseline_kpa"])
                await broadcast(current_config_message())
    finally:
        clients.discard(websocket)
        print(f"[-] Client disconnesso, totale: {len(clients)}")


async def telemetry_loop() -> None:
    interval = 1.0 / TELEMETRY_HZ
    while True:
        await asyncio.sleep(interval)
        with state_lock:
            boost = state["boost_kpa"]
            threshold = state["alarm_threshold_kpa"]
        msg = json.dumps({
            "type": "telemetry",
            "ts": int(time.time() * 1000),
            "alarm": boost >= threshold,
            "sensors": [
                {"id": "boost", "type": "pressure", "value": boost, "unit": "kPa"}
            ],
        })
        await broadcast(msg)


async def server_main() -> None:
    global main_loop
    main_loop = asyncio.get_running_loop()
    async with websockets.serve(handler, HOST, PORT):
        local_ip = socket.gethostbyname(socket.gethostname())
        print(f"Server WebSocket avviato su ws://{local_ip}:{PORT}/ e ws://{HOST}:{PORT}/")
        print("Nell'app: Impostazioni > IP server > (l'IP del PC sulla LAN, es. 192.168.1.22)")
        await telemetry_loop()


def start_server_thread() -> None:
    threading.Thread(target=lambda: asyncio.run(server_main()), daemon=True).start()


def set_boost_kpa(value_kpa: float) -> None:
    with state_lock:
        state["boost_kpa"] = value_kpa


def build_gui() -> None:
    root = tk.Tk()
    root.title("Mock ESP32 - Potenziometro Boost")
    root.geometry("420x260")

    tk.Label(
        root,
        text="Potenziometro virtuale boost (kPa relativi)",
        font=("Segoe UI", 11, "bold"),
    ).pack(pady=(16, 4))

    value_var = tk.DoubleVar(value=0.0)
    value_label = tk.Label(root, text="0 kPa (0.00 bar)", font=("Segoe UI", 20))
    value_label.pack(pady=4)

    def on_slide(_evt=None):
        v = value_var.get()
        value_label.config(text=f"{v:.0f} kPa ({v / 100:.2f} bar)")
        set_boost_kpa(v)

    slider = ttk.Scale(
        root, from_=0, to=300, orient="horizontal",
        variable=value_var, command=on_slide, length=360
    )
    slider.pack(pady=8)

    # Alcuni preset comodi per testare scatti/salti rapidi (stress fluidita')
    preset_frame = tk.Frame(root)
    preset_frame.pack(pady=8)

    def preset(v: float):
        value_var.set(v)
        on_slide()

    for label, v in [("Idle (0)", 0), ("Mid (100)", 100), ("Warn 1.7bar (170)", 170), ("Max (300)", 300)]:
        tk.Button(preset_frame, text=label, command=lambda v=v: preset(v)).pack(side="left", padx=4)

    status_label = tk.Label(root, text="Server in avvio...", fg="gray")
    status_label.pack(pady=(16, 4))

    def update_status():
        n = len(clients)
        status_label.config(
            text=f"Client connessi: {n}",
            fg="green" if n > 0 else "gray",
        )
        root.after(1000, update_status)

    root.after(500, update_status)
    root.mainloop()


if __name__ == "__main__":
    start_server_thread()
    build_gui()
