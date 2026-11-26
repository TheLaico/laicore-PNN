import io

from PIL import Image

from backend import scheduler

GRUPO = {
    "responsable": "Ana Gómez",
    "personas": 3,
    "sendero": "Valle de las Tumbas",
    "contacto": "300 000 0000",
    "regreso_estimado": "2026-11-26T14:00:00",  # hora de Colombia
}


def check_in(cliente, **cambios):
    r = cliente.post("/api/visitas", json={**GRUPO, **cambios})
    assert r.status_code == 201, r.text
    return r.json()


def test_check_in_devuelve_codigo_y_hora_en_colombia(cliente):
    v = check_in(cliente)
    assert len(v["codigo"]) == 6
    assert v["estado"] == "en_montana"
    assert v["regreso_estimado"] == "2026-11-26T14:00:00-05:00"


def test_hora_de_regreso_en_el_pasado_se_rechaza(cliente):
    r = cliente.post("/api/visitas", json={**GRUPO, "regreso_estimado": "2026-11-26T07:00:00"})
    assert r.status_code == 422


def test_datos_invalidos_se_rechazan(cliente):
    assert cliente.post("/api/visitas", json={**GRUPO, "personas": 0}).status_code == 422
    assert cliente.post("/api/visitas", json={**GRUPO, "responsable": ""}).status_code == 422


def test_check_out(cliente):
    v = check_in(cliente)
    r = cliente.post(f"/api/visitas/{v['codigo'].lower()}/checkout")  # acepta minúsculas
    assert r.status_code == 200
    assert r.json()["estado"] == "salio"
    assert cliente.post(f"/api/visitas/{v['codigo']}/checkout").status_code == 409
    assert cliente.get("/api/visitas").json() == []


def test_codigo_inexistente(cliente):
    assert cliente.post("/api/visitas/ZZZZZZ/checkout").status_code == 404


def test_alerta_solo_despues_de_la_tolerancia(cliente, reloj):
    v = check_in(cliente)  # regreso 14:00 COT = 19:00 UTC; tolerancia 15 min
    reloj.avanzar(hours=6, minutes=14)  # 14:14 COT
    assert cliente.get("/api/alertas").json() == []
    reloj.avanzar(minutes=31)  # 14:45 COT
    alertas = cliente.get("/api/alertas").json()
    assert [a["codigo"] for a in alertas] == [v["codigo"]]
    assert alertas[0]["minutos_retraso"] == 45
    assert "3 personas" in alertas[0]["resumen"]
    assert "a las 14:00" in alertas[0]["resumen"]
    assert "45 min de retraso" in alertas[0]["resumen"]


def test_check_out_quita_la_alerta(cliente, reloj):
    v = check_in(cliente)
    reloj.avanzar(hours=8)
    assert len(cliente.get("/api/alertas").json()) == 1
    cliente.post(f"/api/visitas/{v['codigo']}/checkout")
    assert cliente.get("/api/alertas").json() == []


def test_planificador_marca_alerta_una_sola_vez(cliente, reloj):
    v = check_in(cliente)
    assert scheduler.revisar() == []
    reloj.avanzar(hours=7)
    assert scheduler.revisar() == [v["codigo"]]
    assert scheduler.revisar() == []


def test_atender_alerta(cliente, reloj):
    v = check_in(cliente)
    reloj.avanzar(hours=7)
    r = cliente.post(f"/api/visitas/{v['codigo']}/atender", json={"nota": "Sale patrulla"})
    assert r.json()["nota_guardaparques"] == "Sale patrulla"
    assert r.json()["alerta_atendida"] is not None


def test_qr_es_una_imagen_png(cliente):
    # El contenido del QR se verificará al escanearlo con la app (ML Kit).
    v = check_in(cliente)
    r = cliente.get(v["qr_url"])
    assert r.headers["content-type"] == "image/png"
    assert Image.open(io.BytesIO(r.content)).size[0] > 100


def test_energia_simulada_en_el_pc(cliente):
    e = cliente.get("/api/energia").json()
    assert e["simulado"] is True
    assert 3 < e["potencia_w"] < 5


def test_senderos(cliente):
    assert any(s["nombre"] == "Valle de las Tumbas" for s in cliente.get("/api/senderos").json())
