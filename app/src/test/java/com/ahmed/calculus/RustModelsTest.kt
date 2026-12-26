package com.ahmed.calculus.core.rust

import com.ahmed.calculus.core.settings.DecimalSeparator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RustModelsTest {

    @Test
    fun parseScalarOutput_handlesSuccessErrorAndDecimalSeparator() {
        val okJson = """{"ok":true,"value":14.5,"formatted":"14.5","error":null}"""
        val resDot = RustBridge.parseScalarOutput(okJson, DecimalSeparator.DOT)
        assertTrue(resDot.ok)
        assertEquals(14.5, resDot.value!!, 1e-12)
        assertEquals("14.5", resDot.formatted)
        assertNull(resDot.error)

        val resComma = RustBridge.parseScalarOutput(okJson, DecimalSeparator.COMMA)
        assertEquals("14,5", resComma.formatted)

        val errJson = """{"ok":false,"value":null,"formatted":"","error":"Division by zero"}"""
        val resErr = RustBridge.parseScalarOutput(errJson, DecimalSeparator.DOT)
        assertFalse(resErr.ok)
        assertEquals("Division by zero", resErr.error)
    }

    @Test
    fun eval2dAndTrace2dJsonRoundTrip() {
        val req = Eval2dRequest(
            exprs = listOf(
                CurveSpec(
                    id = "f1",
                    expr = "x^2-1",
                    mode = "cart",
                    showDeriv = true,
                    integral = IntegralRange(0.0, 1.0)
                )
            ),
            params = mapOf("a" to 2.0),
            xMin = -5.0,
            xMax = 5.0,
            yMin = -5.0,
            yMax = 5.0,
            samples = 200
        )
        val reqJson = req.toJsonString()
        assertTrue(reqJson.contains("\"showDeriv\":true"))
        assertTrue(reqJson.contains("\"a\":2"))

        val respJson = """
        {
          "ok": true,
          "curves": [
            {
              "id": "f1",
              "segments": [[[-1.0, 0.0], [0.0, -1.0], [1.0, 0.0]]],
              "derivSegments": [[[-1.0, -2.0], [1.0, 2.0]]],
              "integralPoly": [[0.0, 0.0], [0.0, -1.0], [1.0, 0.0], [1.0, 0.0]],
              "criticalPoints": [{"kind": "root", "x": 1.0, "y": 0.0}],
              "error": null
            }
          ],
          "intersections": [{"x": 0.0, "y": -1.0, "a": "f1", "b": "f2"}]
        }
        """.trimIndent()
        val parsed = RustBridge.parseEval2dOutput(respJson)
        assertTrue(parsed.ok)
        assertEquals(1, parsed.curves.size)
        assertEquals(3, parsed.curves[0].segments[0].size)
        assertEquals(1, parsed.curves[0].criticalPoints.size)
        assertEquals(1, parsed.intersections.size)

        val traceJson = """
        {"ok":true,"x":1.0,"y":0.0,"dy":2.0,"snapped":{"kind":"root","x":1.0,"y":0.0}}
        """.trimIndent()
        val trace = RustBridge.parseTrace2dOutput(traceJson)
        assertTrue(trace.ok)
        assertEquals(1.0, trace.x, 1e-12)
        assertEquals(2.0, trace.dy!!, 1e-12)
        assertNotNull(trace.snapped)

        val traceReqWithoutY = Trace2dRequest(
            expr = "x^2",
            mode = "cart",
            x = 1.5,
            xMin = -5.0,
            xMax = 5.0
        ).toJsonString()
        assertFalse(traceReqWithoutY.contains("\"y\":"))

        val traceReqWithY = Trace2dRequest(
            expr = "(x^2 + y^2) - (9)",
            mode = "implicit",
            x = 1.8,
            y = 2.4,
            xMin = -8.0,
            xMax = 8.0
        ).toJsonString()
        assertTrue(traceReqWithY.contains("\"mode\":\"implicit\""))
        assertTrue(traceReqWithY.contains("\"y\":2.4"))
    }

    @Test
    fun eval3dAndControlOutputParsing() {
        val eval3dJson = """
        {"ok":true,"nx":2,"ny":2,"zMin":0.0,"zMax":2.0,"points":[[[0.0,0.0,0.0],[1.0,0.0,1.0]],[[0.0,1.0,1.0],[1.0,1.0,2.0]]]}
        """.trimIndent()
        val res3d = RustBridge.parseEval3dOutput(eval3dJson)
        assertTrue(res3d.ok)
        assertEquals(2, res3d.nx)
        assertEquals(2.0, res3d.points[1][1].z, 1e-12)

        val ctrlJson = """
        {
          "ok": true,
          "bode": {"freq": [0.1, 1.0], "magDb": [0.0, -3.0], "phaseDeg": [-5.7, -45.0]},
          "nyquist": null,
          "phase": {"trajectories": [[[1.0, 0.0], [0.9, 0.1]]], "vectors": [[0.0, 0.0, 0.0, 0.0]]}
        }
        """.trimIndent()
        val ctrl = RustBridge.parseControlOutput(ctrlJson)
        assertTrue(ctrl.ok)
        assertEquals(2, ctrl.bode!!.freq.size)
        assertEquals(-45.0, ctrl.bode!!.phaseDeg[1], 1e-12)
        assertEquals(1, ctrl.phase!!.vectors.size)
    }

    @Test
    fun eval2dInteractiveAndEvalTableRoundTrip() {
        val interactiveReq = Eval2dRequest(
            exprs = listOf(CurveSpec(id = "c1", expr = "sin(x)", mode = "cart")),
            xMin = -8.0,
            xMax = 8.0,
            yMin = -6.0,
            yMax = 6.0,
            samples = 180,
            interactive = true
        )
        val reqJson = interactiveReq.toJsonString()
        assertTrue(reqJson.contains("\"interactive\":true"))
        assertTrue(reqJson.contains("\"samples\":180"))

        val tableReq = EvalTableRequest(
            exprs = listOf(CurveSpec(id = "c1", expr = "x^2", mode = "cart")),
            params = mapOf("a" to 1.0),
            values = listOf(-1.0, 0.0, 2.0)
        )
        val tableJson = tableReq.toJsonString()
        assertTrue(tableJson.contains("\"values\":[-1,0,2]") || tableJson.contains("\"values\":[-1.0,0.0,2.0]"))

        val tableResp = """{"ok":true,"rows":[["1"],["0"],["4"]]}"""
        val parsed = RustBridge.parseEvalTableOutput(tableResp)
        assertTrue(parsed.ok)
        assertEquals(3, parsed.rows.size)
        assertEquals(listOf("4"), parsed.rows[2])

        val errResp = """{"ok":false,"error":"Invalid evalTable payload"}"""
        val parsedErr = RustBridge.parseEvalTableOutput(errResp)
        assertFalse(parsedErr.ok)
        assertEquals("Invalid evalTable payload", parsedErr.error)
    }

    @Test
    fun parseControlOutput_preservesNaNAtSingularities() {
        val nyqJson = """
        {
          "ok": true,
          "bode": {"freq": [1.0], "magDb": [-300.0], "phaseDeg": [null]},
          "nyquist": {
            "freq": [0.5, 1.0],
            "re": [1.33, null],
            "im": [0.0, null],
            "points": [[1.33, 0.0], [null, null]]
          },
          "phase": null
        }
        """.trimIndent()
        val ctrl = RustBridge.parseControlOutput(nyqJson)
        assertTrue(ctrl.ok)
        assertTrue(ctrl.bode!!.phaseDeg[0].isNaN())
        val nyq = ctrl.nyquist!!
        assertEquals(1.33, nyq.points[0].x, 1e-12)
        assertEquals(0.0, nyq.points[0].y, 1e-12)
        assertTrue(nyq.re[1].isNaN())
        assertTrue(nyq.im[1].isNaN())
        assertTrue(nyq.points[1].x.isNaN())
        assertTrue(nyq.points[1].y.isNaN())
    }

    @Test
    fun controlRequest_serializesInteractiveFlag() {
        val defaultReq = ControlRequest(kind = "phase", dx = "-y", dy = "x")
        assertFalse(defaultReq.interactive)
        assertTrue(defaultReq.toJsonString().contains("\"interactive\":false"))

        val interactiveReq = ControlRequest(kind = "phase", dx = "-y", dy = "x", interactive = true)
        assertTrue(interactiveReq.toJsonString().contains("\"interactive\":true"))
    }

    @Test
    fun parseTrace2dOutput_parsesOptionalParamAndRadius() {
        val polarJson = """{"ok":true,"x":-1.0,"y":-1.732,"dy":null,"snapped":null,"param":1.04719755,"r":-2.0}"""
        val polar = RustBridge.parseTrace2dOutput(polarJson)
        assertTrue(polar.ok)
        assertEquals(-1.0, polar.x, 1e-12)
        assertEquals(-1.732, polar.y, 1e-12)
        assertNull(polar.dy)
        assertEquals(1.04719755, polar.param!!, 1e-8)
        assertEquals(-2.0, polar.r!!, 1e-12)

        val paramJson = """{"ok":true,"x":6.0,"y":9.0,"dy":3.0,"snapped":null,"param":3.0}"""
        val param = RustBridge.parseTrace2dOutput(paramJson)
        assertTrue(param.ok)
        assertEquals(3.0, param.param!!, 1e-12)
        assertNull(param.r)
        assertEquals(3.0, param.dy!!, 1e-12)

        val legacyJson = """{"ok":true,"x":2.0,"y":4.0,"dy":4.0,"snapped":null}"""
        val legacy = RustBridge.parseTrace2dOutput(legacyJson)
        assertTrue(legacy.ok)
        assertNull(legacy.param)
        assertNull(legacy.r)

        val explicitNullJson = """{"ok":true,"x":2.0,"y":4.0,"dy":null,"snapped":null,"param":null,"r":null}"""
        val explicitNull = RustBridge.parseTrace2dOutput(explicitNullJson)
        assertTrue(explicitNull.ok)
        assertNull(explicitNull.param)
        assertNull(explicitNull.r)
    }
}
