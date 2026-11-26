"""Pruebas del motor de triaje. Correr desde la raíz del proyecto:

    python -m unittest triaje.test_motor -v
"""
import unittest

from triaje.motor import Motor

M = Motor()


def nivel(sintomas, altitud=None, ritmo=None):
    return M.evaluar(sintomas, altitud, ritmo).nivel


class Integridad(unittest.TestCase):
    def test_cada_sintoma_solo_produce_un_nivel(self):
        # Nunca debe pasar que un síntoma reconocido quede sin respuesta, a ninguna altitud.
        for s in M.ids:
            for alt in (0, None, 5000):
                with self.subTest(sintoma=s, altitud=alt):
                    self.assertNotEqual(nivel([s], alt), "sin_datos")

    def test_todas_las_reglas_citan_fuente(self):
        for r in M.reglas:
            self.assertTrue(r.get("fuente"), r["id"])

    def test_todo_sintoma_tiene_pregunta_para_la_version_liviana(self):
        for s in M.sintomas:
            self.assertTrue(s["pregunta"].endswith("?"), s["id"])


class Niveles(unittest.TestCase):
    def test_sin_sintomas_es_sin_datos(self):
        self.assertEqual(nivel([]), "sin_datos")

    def test_sintomas_inventados_se_ignoran(self):
        r = M.evaluar(["dolor_de_alma"])
        self.assertEqual(r.nivel, "sin_datos")
        self.assertEqual(r.ignorados, ["dolor_de_alma"])

    def test_solo_dolor_de_cabeza_es_verde(self):
        self.assertEqual(nivel(["dolor_cabeza"], 4200), "verde")

    def test_mal_agudo_de_montana_es_amarillo(self):
        self.assertEqual(nivel(["dolor_cabeza", "mareo"], 4200), "amarillo")

    def test_mal_agudo_bajo_2500_no_escala(self):
        self.assertEqual(nivel(["dolor_cabeza", "mareo"], 2000), "verde")

    def test_sin_gps_se_asume_altura(self):
        self.assertEqual(nivel(["dolor_cabeza", "nauseas"], None), "amarillo")

    def test_ascenso_rapido_escala_a_amarillo(self):
        self.assertEqual(nivel(["mareo"], 4200, ritmo=600), "amarillo")
        self.assertEqual(nivel(["mareo"], 4200, ritmo=200), "verde")
        self.assertEqual(nivel(["mareo"], 4200, ritmo=None), "verde")

    def test_confusion_es_rojo(self):
        self.assertEqual(nivel(["confusion"]), "rojo")

    def test_falta_de_aire_en_reposo_es_rojo(self):
        self.assertEqual(nivel(["falta_aire_reposo"], 4800), "rojo")

    def test_temblor_es_amarillo_y_dejar_de_temblar_es_rojo(self):
        self.assertEqual(nivel(["temblor"]), "amarillo")
        self.assertEqual(nivel(["temblor_dejo"]), "rojo")

    def test_gana_el_mas_grave(self):
        self.assertEqual(nivel(["sed_intensa", "dolor_cabeza", "dificultad_caminar"], 4500), "rojo")


class Textos(unittest.TestCase):
    def test_rojo_empieza_con_bajar(self):
        r = M.evaluar(["confusion"])
        self.assertTrue(r.acciones[0].startswith("Baja de inmediato"))

    def test_incluye_textos_de_cada_condicion_sin_repetir(self):
        r = M.evaluar(["dolor_cabeza", "nauseas", "temblor"], 4200)
        self.assertIn("Evita el alcohol.", r.acciones)
        self.assertIn("No frotes la zona.", M.evaluar(["piel_blanca_dura"]).acciones)
        self.assertEqual(len(r.acciones), len(set(r.acciones)))

    def test_no_mezcla_consejos_de_niveles_menores(self):
        r = M.evaluar(["dolor_cabeza", "mareo"], 4200)
        self.assertNotIn("Toma agua y descansa unos minutos.", r.acciones)

    def test_siempre_trae_aviso_medico(self):
        self.assertIn("no reemplaza", M.evaluar(["mareo"]).aviso)


if __name__ == "__main__":
    unittest.main()
