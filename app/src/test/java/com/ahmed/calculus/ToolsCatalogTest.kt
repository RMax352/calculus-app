package com.ahmed.calculus

import com.ahmed.calculus.core.expr.MathKeyToken
import com.ahmed.calculus.core.i18n.Translator
import com.ahmed.calculus.core.sympy.SympyBridge
import com.ahmed.calculus.core.sympy.SympyResult
import com.ahmed.calculus.core.text.SearchNormalizer
import com.ahmed.calculus.ui.screens.tools.ActiveEditorField
import com.ahmed.calculus.ui.screens.tools.BeamLoad
import com.ahmed.calculus.ui.screens.tools.BeamLoadKind
import com.ahmed.calculus.ui.screens.tools.ForceRow
import com.ahmed.calculus.ui.screens.tools.KinematicsMode
import com.ahmed.calculus.ui.screens.tools.MultiBound
import com.ahmed.calculus.ui.screens.tools.MultiCoord
import com.ahmed.calculus.ui.screens.tools.SeriesMode
import com.ahmed.calculus.ui.screens.tools.TangentAreaMode
import com.ahmed.calculus.ui.screens.tools.ToolCategory
import com.ahmed.calculus.ui.screens.tools.ToolId
import com.ahmed.calculus.ui.screens.tools.ToolsCatalog
import com.ahmed.calculus.ui.screens.tools.ToolsPayloadBuilder
import com.ahmed.calculus.ui.screens.tools.ToolsViewModel
import com.ahmed.calculus.ui.screens.tools.UnitCategory
import com.ahmed.calculus.ui.screens.tools.Vector3dOp
import com.ahmed.calculus.ui.screens.tools.VectorCalcOp
import com.ahmed.calculus.ui.screens.tools.computeToolHubCardHeightDp
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolsCatalogTest {

    private val arabicRegex = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF]")

    @Test
    fun catalogHasExactly15ToolsAcross4Categories() {
        assertEquals(4, ToolCategory.entries.size)
        assertEquals(15, ToolId.entries.size)
        assertEquals(15, ToolsCatalog.allTools.size)
        assertEquals(ToolId.entries.toSet(), ToolsCatalog.allTools.map { it.id }.toSet())

        val grouped = ToolsCatalog.groupedByCategory(query = "", isPt = true)
        assertEquals(4, grouped.size)

        val counts = grouped.associate { (cat, list) -> cat to list.size }
        assertEquals(4, counts[ToolCategory.CALCULUS_ADV])
        assertEquals(3, counts[ToolCategory.VECTOR_LINEAR])
        assertEquals(4, counts[ToolCategory.MECH_ENG])
        assertEquals(4, counts[ToolCategory.COMPLEX_STATS])

        ToolsCatalog.allTools.forEach { tool ->
            assertTrue("PT title blank for ${tool.id}", tool.titlePt.isNotBlank())
            assertTrue("EN title blank for ${tool.id}", tool.titleEn.isNotBlank())
            assertTrue("PT subtitle blank for ${tool.id}", tool.subtitlePt.isNotBlank())
            assertTrue("EN subtitle blank for ${tool.id}", tool.subtitleEn.isNotBlank())
            assertFalse("Arabic leaked in ${tool.id}", arabicRegex.containsMatchIn(tool.titlePt + tool.titleEn + tool.subtitlePt + tool.subtitleEn))
        }
    }

    private fun assertValidCatalogLatex(context: String, text: String) {
        assertEquals(
            "Unbalanced \$ delimiters in $context: $text",
            0,
            text.count { it == '$' } % 2
        )
        assertFalse(
            "Escaped prime \\' found in $context: $text",
            text.contains("\\'")
        )
        assertFalse(
            "Arabic leaked in $context: $text",
            arabicRegex.containsMatchIn(text)
        )
    }

    @Test
    fun all15ToolsAndAll12PresetLists_haveValidLocalizedLatexAndDisplayFallbacks() {
        ToolsCatalog.allTools.forEach { tool ->
            assertValidCatalogLatex("${tool.id}.subtitleLatexPt", tool.subtitleLatexPt)
            assertValidCatalogLatex("${tool.id}.subtitleLatexEn", tool.subtitleLatexEn)
            val displayPt = tool.subtitleDisplay(isPt = true)
            val displayEn = tool.subtitleDisplay(isPt = false)
            assertTrue("PT subtitleDisplay blank for ${tool.id}", displayPt.isNotBlank())
            assertTrue("EN subtitleDisplay blank for ${tool.id}", displayEn.isNotBlank())
            assertEquals(tool.subtitleLatexPt.ifBlank { tool.subtitlePt }, displayPt)
            assertEquals(tool.subtitleLatexEn.ifBlank { tool.subtitleEn }, displayEn)
            assertValidCatalogLatex("${tool.id}.subtitleDisplay(pt)", displayPt)
            assertValidCatalogLatex("${tool.id}.subtitleDisplay(en)", displayEn)
        }

        val exprPresetLists = listOf(
            "analyzePresets" to ToolsCatalog.analyzePresets,
            "taylorPresets" to ToolsCatalog.taylorPresets,
            "fourierPresets" to ToolsCatalog.fourierPresets,
            "tangentPresets" to ToolsCatalog.tangentPresets,
            "areaPresets" to ToolsCatalog.areaPresets,
            "complexPresets" to ToolsCatalog.complexPresets,
            "statsPresets" to ToolsCatalog.statsPresets
        )
        val allPresetEntries: List<Pair<String, List<Array<String>>>> = exprPresetLists.map { (name, list) ->
            name to list.map { arrayOf(it.labelPt, it.labelEn, it.labelLatexPt, it.labelLatexEn, it.displayLabel(true), it.displayLabel(false)) }
        } + listOf(
            "beamPresets" to ToolsCatalog.beamPresets.map { arrayOf(it.labelPt, it.labelEn, it.labelLatexPt, it.labelLatexEn, it.displayLabel(true), it.displayLabel(false)) },
            "forcesPresets" to ToolsCatalog.forcesPresets.map { arrayOf(it.labelPt, it.labelEn, it.labelLatexPt, it.labelLatexEn, it.displayLabel(true), it.displayLabel(false)) },
            "suvatPresets" to ToolsCatalog.suvatPresets.map { arrayOf(it.labelPt, it.labelEn, it.labelLatexPt, it.labelLatexEn, it.displayLabel(true), it.displayLabel(false)) },
            "projectilePresets" to ToolsCatalog.projectilePresets.map { arrayOf(it.labelPt, it.labelEn, it.labelLatexPt, it.labelLatexEn, it.displayLabel(true), it.displayLabel(false)) },
            "unitPresets" to ToolsCatalog.unitPresets.map { arrayOf(it.labelPt, it.labelEn, it.labelLatexPt, it.labelLatexEn, it.displayLabel(true), it.displayLabel(false)) }
        )

        assertEquals(12, allPresetEntries.size)
        for ((listName, presets) in allPresetEntries) {
            assertTrue("$listName must not be empty", presets.isNotEmpty())
            presets.forEachIndexed { idx, fields ->
                val labelPt = fields[0]
                val labelEn = fields[1]
                val latexPt = fields[2]
                val latexEn = fields[3]
                val displayPt = fields[4]
                val displayEn = fields[5]
                assertTrue("$listName[$idx].labelPt blank", labelPt.isNotBlank())
                assertTrue("$listName[$idx].labelEn blank", labelEn.isNotBlank())
                assertTrue("$listName[$idx].displayLabel(pt) blank", displayPt.isNotBlank())
                assertTrue("$listName[$idx].displayLabel(en) blank", displayEn.isNotBlank())
                assertEquals(latexPt.ifBlank { labelPt }, displayPt)
                assertEquals(latexEn.ifBlank { labelEn }, displayEn)
                assertValidCatalogLatex("$listName[$idx].labelPt", labelPt)
                assertValidCatalogLatex("$listName[$idx].labelEn", labelEn)
                assertValidCatalogLatex("$listName[$idx].labelLatexPt", latexPt)
                assertValidCatalogLatex("$listName[$idx].labelLatexEn", latexEn)
                assertValidCatalogLatex("$listName[$idx].displayLabel(pt)", displayPt)
                assertValidCatalogLatex("$listName[$idx].displayLabel(en)", displayEn)
            }
        }
    }

    @Test
    fun searchMatchesPtBrEnAndAccentInsensitiveKeywords() {
        assertEquals(15, ToolsCatalog.search("", isPt = true).size)

        assertTrue(ToolsCatalog.search("viga", isPt = true).any { it.id == ToolId.BEAM })
        assertTrue(ToolsCatalog.search("beam", isPt = false).any { it.id == ToolId.BEAM })
        assertTrue(ToolsCatalog.search("estatistica", isPt = true).any { it.id == ToolId.STATS })
        assertTrue(ToolsCatalog.search("rotacional", isPt = true).any { it.id == ToolId.VECTOR_CALC })
        assertTrue(ToolsCatalog.search("curl", isPt = false).any { it.id == ToolId.VECTOR_CALC })
        assertTrue(ToolsCatalog.search("projecao", isPt = true).any { it.id == ToolId.VECTORS_3D })
        assertTrue(ToolsCatalog.search("laplace", isPt = true).any { it.id == ToolId.ODE_TRANSFORMS })
        assertTrue(ToolsCatalog.search("fasor", isPt = true).any { it.id == ToolId.COMPLEX_PHASOR })
        assertTrue(ToolsCatalog.search("mpa", isPt = true).any { it.id == ToolId.UNITS })
        assertTrue(ToolsCatalog.search("suvat", isPt = true).any { it.id == ToolId.KINEMATICS })
        assertTrue(ToolsCatalog.search("inflexão", isPt = true).any { it.id == ToolId.FUNC_ANALYZE })
        assertTrue(ToolsCatalog.search("autovalores", isPt = true).any { it.id == ToolId.MATRIX })

        // Shared NFD normalizer & multi-token accent-insensitive matching
        assertEquals(
            SearchNormalizer.normalize("  Integração  de  Potência  "),
            ToolsCatalog.normalizeQuery("  Integração  de  Potência  ")
        )
        assertEquals("integracao", ToolsCatalog.normalizeQuery("Integração"))
        assertTrue(ToolsCatalog.search("estatistica media", isPt = true).any { it.id == ToolId.STATS })
        assertTrue(ToolsCatalog.search("conversor potencia", isPt = true).any { it.id == ToolId.UNITS })
        assertTrue(ToolsCatalog.search("calculo avancado serie", isPt = true).any { it.id == ToolId.TAYLOR_FOURIER })

        assertTrue(ToolsCatalog.search("zzzzzz_nonexistent_tool", isPt = true).isEmpty())
    }

    @Test
    fun all15DefaultPayloadsAreNonEmptyAndWellFormed() {
        ToolId.entries.forEach { id ->
            val p = ToolsCatalog.defaultPayload(id)
            assertTrue("Empty kind for $id", p.kind.isNotBlank())
            assertTrue("Empty primary arg 'a' for $id", p.a.isNotBlank())
        }
    }

    @Test
    fun calculusAdvPayloadBuildersMatchApiContracts() {
        val an = ToolsPayloadBuilder.buildAnalyze("x^3 - 3*x")
        assertEquals("analyze", an.kind)
        assertEquals("x^3 - 3*x", an.a)

        val tay = ToolsPayloadBuilder.buildSeries(SeriesMode.TAYLOR, "sin(x)", "0", 5)
        assertEquals("taylor", tay.kind)
        assertEquals("sin(x)", tay.a)
        assertEquals("0", tay.b)
        assertEquals("5", tay.c)

        val fou = ToolsPayloadBuilder.buildSeries(SeriesMode.FOURIER, "x", "pi", 3)
        assertEquals("fourier", fou.kind)
        assertEquals("x", fou.a)
        assertEquals("pi", fou.b)
        assertEquals("3", fou.c)

        val tan = ToolsPayloadBuilder.buildTangentOrArea(TangentAreaMode.TANGENT, "x^2 + 1", "2")
        assertEquals("tangent", tan.kind)
        assertEquals("x^2 + 1", tan.a)
        assertEquals("2", tan.b)

        val area = ToolsPayloadBuilder.buildTangentOrArea(TangentAreaMode.AREA, "x", "x^2", "0", "1", false)
        assertEquals("area", area.kind)
        assertEquals("x", area.a)
        assertEquals("x^2", area.b)
        assertEquals("0", area.c)
        assertEquals("1", area.d)

        val areaAuto = ToolsPayloadBuilder.buildTangentOrArea(TangentAreaMode.AREA, "4 - x^2", "0", "0", "1", true)
        assertEquals("", areaAuto.c)
        assertEquals("", areaAuto.d)

        val bounds = listOf(MultiBound("y", "0", "x"), MultiBound("x", "0", "1"))
        val multi = ToolsPayloadBuilder.buildMultiIntegral("x*y", MultiCoord.CART, bounds)
        assertEquals("multi", multi.kind)
        val obj = JSONObject(multi.b)
        assertEquals("cart", obj.getString("coord"))
        assertEquals(2, obj.getJSONArray("spec").length())
        assertEquals("y", obj.getJSONArray("spec").getJSONArray(0).getString(0))

        val swap = ToolsPayloadBuilder.buildMultiSwap("x*y", bounds)
        assertEquals("swap", swap.kind)
        assertEquals(2, JSONArray(swap.b).length())
    }

    @Test
    fun vectorAndMatrixPayloadBuildersMatchApiContracts() {
        val grad = ToolsPayloadBuilder.buildVectorCalc(VectorCalcOp.GRAD, "x^2*y + y*z^2", "", "", "", use3d = true)
        assertEquals("grad", grad.kind)
        assertEquals("x,y,z", grad.b)

        val div = ToolsPayloadBuilder.buildVectorCalc(VectorCalcOp.DIV, "", "x^2", "y^2", "z^2", use3d = true)
        assertEquals("vec", div.kind)
        assertEquals("x^2, y^2, z^2", div.a)
        assertEquals("div", div.b)
        assertEquals("x,y,z", div.c)

        val curl = ToolsPayloadBuilder.buildVectorCalc(VectorCalcOp.CURL, "", "-y", "x", "0", use3d = false)
        assertEquals("vec", curl.kind)
        assertEquals("curl", curl.b)
        assertEquals("x,y,z", curl.c)

        val dot = ToolsPayloadBuilder.buildVectors3d(Vector3dOp.DOT, "1", "2", "3", "4", "-1", "2")
        assertEquals("vecb", dot.kind)
        assertEquals("dot", dot.b)
        assertEquals("1, 2, 3", dot.a)
        assertEquals("4, -1, 2", dot.c)

        val angle = ToolsPayloadBuilder.buildVectors3d(Vector3dOp.ANGLE, "1", "2", "3", "4", "-1", "2")
        assertEquals("matrix", angle.kind)
        assertEquals("angle", angle.b)
        assertEquals("[[1],[2],[3]]", angle.a)
        assertEquals("[[4],[-1],[2]]", angle.c)

        val proj = ToolsPayloadBuilder.buildVectors3d(Vector3dOp.PROJ, "1", "2", "3", "4", "-1", "2")
        assertEquals("matrix", proj.kind)
        assertEquals("proj", proj.b)

        val solve = ToolsPayloadBuilder.buildMatrix(
            grid = listOf(listOf("2", "1"), listOf("1", "3")),
            op = "solve",
            rhsVector = listOf("5", "7")
        )
        assertEquals("matrix", solve.kind)
        assertEquals("[[2,1],[1,3]]", solve.a)
        assertEquals("solve", solve.b)
        assertEquals("[[5],[7]]", solve.c)
    }

    @Test
    fun mechEngAndGeneralPayloadBuildersMatchApiContracts() {
        assertEquals(3, ToolsCatalog.beamPresets.size)
        val beam = ToolsPayloadBuilder.buildBeam(
            spanL = "6",
            loads = listOf(
                BeamLoad(BeamLoadKind.POINT, "10", "2"),
                BeamLoad(BeamLoadKind.DISTRIBUTED, "3", "3", "6")
            )
        )
        assertEquals("beam", beam.kind)
        assertEquals("L=6; P=10@2; w=3@3-6", beam.a)

        val forces = ToolsPayloadBuilder.buildForces(listOf(ForceRow("100", "30"), ForceRow("80", "120")))
        assertEquals("forces", forces.kind)
        assertEquals("100 30; 80 120", forces.a)

        val suvat = ToolsPayloadBuilder.buildKinematics(
            mode = KinematicsMode.SUVAT,
            s = "", u = "0", v = "", a = "9.81", t = "3",
            projV0 = "20", projAngle = "30", projH0 = "0", projG = "9.81"
        )
        assertEquals("suvat", suvat.kind)
        assertEquals("u=0; a=9.81; t=3", suvat.a)

        val proj = ToolsPayloadBuilder.buildKinematics(
            mode = KinematicsMode.PROJECTILE,
            s = "", u = "", v = "", a = "", t = "",
            projV0 = "25", projAngle = "45", projH0 = "0", projG = "9.81"
        )
        assertEquals("proj", proj.kind)
        assertEquals("v0=25; angle=45; h0=0; g=9.81", proj.a)

        val uPressure = ToolsPayloadBuilder.buildUnits(UnitCategory.PRESSURE, "10", "MPa", "psi")
        assertEquals("units", uPressure.kind)
        assertEquals("10 MPa to psi", uPressure.a)

        val uTorque = ToolsPayloadBuilder.buildUnits(UnitCategory.ENERGY, "", "", "", customExpression = "5 kN * 3 m to N*m")
        assertEquals("units", uTorque.kind)
        assertEquals("5 kN * 3 m to N*m", uTorque.a)

        val uTemp = ToolsPayloadBuilder.buildUnits(UnitCategory.TEMP, "100", "C", "F")
        assertEquals("smart", uTemp.kind)
        assertEquals("100 C to F", uTemp.a)

        val prac = ToolsPayloadBuilder.buildPracticeGenerate("diff", 2)
        assertEquals("practice", prac.kind)
        assertEquals("diff:2", prac.a)

        val chk = ToolsPayloadBuilder.buildPracticeCheck("diff", "x^2", "2*x")
        assertEquals("check", chk.kind)
        assertEquals("diff", chk.a)
        assertEquals("x^2", chk.b)
        assertEquals("2*x", chk.c)
    }

    @Test
    fun all8UnitCategoriesEmitValidConversionPayloadsIncludingInchesAndNegativeTemp() {
        assertEquals(8, UnitCategory.entries.size)
        UnitCategory.entries.forEach { cat ->
            val p = ToolsPayloadBuilder.buildUnits(cat, "10", cat.units.first(), cat.units.last())
            val expectedKind = if (cat == UnitCategory.TEMP) "smart" else "units"
            assertEquals("Wrong kind for $cat", expectedKind, p.kind)
            assertEquals("10 ${cat.units.first()} to ${cat.units.last()}", p.a)
        }

        val inToCm = ToolsPayloadBuilder.buildUnits(UnitCategory.LENGTH, "10", "in", "cm")
        assertEquals("units", inToCm.kind)
        assertEquals("10 in to cm", inToCm.a)

        val cmToIn = ToolsPayloadBuilder.buildUnits(UnitCategory.LENGTH, "10", "cm", "in")
        assertEquals("units", cmToIn.kind)
        assertEquals("10 cm to in", cmToIn.a)

        val negTemp = ToolsPayloadBuilder.buildUnits(UnitCategory.TEMP, "-40", "C", "F")
        assertEquals("smart", negTemp.kind)
        assertEquals("-40 C to F", negTemp.a)

        val lowerTemp = ToolsPayloadBuilder.buildUnits(UnitCategory.TEMP, "100", "c", "f")
        assertEquals("smart", lowerTemp.kind)
        assertEquals("100 c to f", lowerTemp.a)
    }

    @Test
    fun sympyResultParsesPendingOverviewFieldsRootsTexAndMatrixSuggestions() {
        val ovJson = """
            {
              "ok": true,
              "kind": "overview",
              "result": "x^2 - 4",
              "latex": "x^{2} - 4",
              "pending_ov": true,
              "ov_arg": "x^2 - 4",
              "ov_n": 7,
              "sections": []
            }
        """.trimIndent()
        val ovRes = SympyResult.fromJson(ovJson)
        assertTrue(ovRes.ok)
        assertTrue(ovRes.pendingOv)
        assertEquals("x^2 - 4", ovRes.ovArg)
        assertEquals(7, ovRes.ovN)
        assertTrue(ovRes.sections.isEmpty())

        val rootsJson = """
            {
              "ok": true,
              "kind": "solve",
              "result": "x = -2, x = 2",
              "rootsTex": "\\begin{array}{l}x_{1} = -2 \\\\ x_{2} = 2\\end{array}",
              "suggest": [
                {"l": "det", "k": "matrix", "a": "[[1,2],[3,4]]", "b": "det"}
              ]
            }
        """.trimIndent()
        val rootsRes = SympyResult.fromJson(rootsJson)
        assertTrue(rootsRes.ok)
        assertFalse(rootsRes.pendingOv)
        assertTrue(rootsRes.rootsTex.contains("x_{1}"))
        assertEquals(1, rootsRes.suggest.size)
        assertEquals("[[1,2],[3,4]]", rootsRes.suggest[0].a)
        assertEquals("det", rootsRes.suggest[0].b)
    }

    @Test
    fun payloadBuilderRemovesSilentFallbacksAndAlignsClearedUnitsToZero() {
        assertEquals("", ToolsPayloadBuilder.buildAnalyze("").a)
        assertEquals("", ToolsPayloadBuilder.buildStats("").a)
        assertEquals("", ToolsPayloadBuilder.buildComplex("").a)
        assertEquals("", ToolsPayloadBuilder.buildOdeOrTransform("ode", "").a)
        assertEquals("", ToolsPayloadBuilder.buildForces(emptyList()).a)

        val clearedUnits = ToolsPayloadBuilder.buildUnits(UnitCategory.TEMP, "", "C", "F")
        assertEquals("smart", clearedUnits.kind)
        assertEquals("0 C to F", clearedUnits.a)

        val commaUnits = ToolsPayloadBuilder.buildUnits(UnitCategory.LENGTH, "12,5", "m", "cm")
        assertEquals("units", commaUnits.kind)
        assertEquals("12.5 m to cm", commaUnits.a)
    }

    @Test
    fun unitsClearedEvaluatesZeroAndIncompleteMinusReturnsLocalizedValidationError() {
        val vm = ToolsViewModel()
        val bridge = SympyBridge(Translator("{}"))
        vm.selectTool(ToolId.UNITS)
        vm.selectUnitCategory(UnitCategory.TEMP)
        vm.setUnitFrom("C")
        vm.setUnitTo("C")

        // Cleared input ("AC") evaluates as 0, never 1
        vm.appendUnitDigit("AC")
        assertEquals("", vm.uiState.value.unitValue)
        vm.computeCurrentTool(bridge, "pt-BR")
        val zeroRes = vm.uiState.value.result
        assertNotNull(zeroRes)
        assertTrue(zeroRes!!.ok)
        assertEquals("0 C", zeroRes.result)

        // Incomplete "-" returns validation error with zero Arabic
        vm.appendUnitDigit("-")
        vm.computeCurrentTool(bridge, "pt-BR")
        val errPt = vm.uiState.value.result
        assertNotNull(errPt)
        assertFalse(errPt!!.ok)
        assertTrue(errPt.error)
        assertFalse("Arabic leaked in pt-BR error", arabicRegex.containsMatchIn(errPt.title + errPt.result))

        vm.computeCurrentTool(bridge, "en")
        val errEn = vm.uiState.value.result
        assertNotNull(errEn)
        assertFalse(errEn!!.ok)
        assertFalse("Arabic leaked in en error", arabicRegex.containsMatchIn(errEn.title + errEn.result))
    }

    @Test
    fun statsAutoCommitsBufferAndBlocksEmptyList() {
        val vm = ToolsViewModel()
        val bridge = SympyBridge(Translator("{}"))
        vm.selectTool(ToolId.STATS)
        vm.clearAllStatsValues()

        // Empty list returns localized validation error
        vm.computeCurrentTool(bridge, "pt-BR")
        val emptyErr = vm.uiState.value.result
        assertNotNull(emptyErr)
        assertFalse(emptyErr!!.ok)
        assertTrue(emptyErr.error)
        assertFalse("Arabic leaked", arabicRegex.containsMatchIn(emptyErr.title + emptyErr.result))

        // Comma decimal separator normalizes to "." internally
        vm.appendStatsDigit("1")
        vm.appendStatsDigit("2")
        vm.appendStatsDigit(",")
        vm.appendStatsDigit("5")
        assertEquals("12.5", vm.uiState.value.statsEntryBuffer)

        // Auto-commit helper appends valid buffer and clears it
        val committed = vm.commitPendingStatsBufferIfValid()
        assertEquals(listOf("12.5"), committed.statsValues)
        assertEquals("", committed.statsEntryBuffer)
        assertNull(vm.validateToolInputs(committed, ToolId.STATS, "en"))

        // Incomplete "-" buffer fails validation
        vm.appendStatsDigit("-")
        val invalidBufErr = vm.validateToolInputs(vm.uiState.value, ToolId.STATS, "en")
        assertNotNull(invalidBufErr)
        assertFalse(invalidBufErr!!.ok)
        assertFalse("Arabic leaked", arabicRegex.containsMatchIn(invalidBufErr.title + invalidBufErr.result))
    }

    @Test
    fun suvatKeypadSubmitEnforcesThreeFilledAndClearResetsEditBuffer() {
        val vm = ToolsViewModel()
        val bridge = SympyBridge(Translator("{}"))
        vm.selectTool(ToolId.KINEMATICS)

        // Open active SUVAT field "u" (initially "0") and clear it
        vm.openFieldEditor(ActiveEditorField.SuvatField("u"), vm.uiState.value.suvatU)
        assertTrue(vm.uiState.value.keypadVisible)
        vm.clearSuvatField("u")
        assertEquals("", vm.uiState.value.suvatU)
        assertFalse(vm.uiState.value.keypadVisible)
        assertNull(vm.uiState.value.activeField)

        // Only 2 filled fields (a, t) -> keypad submit blocks with validation error
        vm.onKeypadSubmit(bridge, "en")
        val err = vm.uiState.value.result
        assertNotNull(err)
        assertFalse(err!!.ok)
        assertTrue(err.result.contains("2/3"))
        assertFalse("Arabic leaked", arabicRegex.containsMatchIn(err.title + err.result))

        // Re-opening "u" after clear and typing "7" does not restore old "0"
        vm.openFieldEditor(ActiveEditorField.SuvatField("u"), vm.uiState.value.suvatU)
        vm.onInsertToken(MathKeyToken.Digit('7'))
        assertEquals("7", vm.uiState.value.suvatU)
        assertNull(vm.validateToolInputs(vm.uiState.value, ToolId.KINEMATICS, "en"))
    }

    @Test
    fun modeSwitchesClearActiveResultAndPreserveEditedExpressions() {
        val vm = ToolsViewModel()
        val bridge = SympyBridge(Translator("{}"))

        // Series: produce a validation error result, edit expression, switch mode -> result cleared & expression preserved
        vm.selectTool(ToolId.TAYLOR_FOURIER)
        vm.openFieldEditor(ActiveEditorField.SeriesExpr, "")
        vm.onClearEditor()
        vm.computeCurrentTool(bridge, "en")
        assertNotNull(vm.uiState.value.result)

        vm.openFieldEditor(ActiveEditorField.SeriesExpr, "cos(2*x)")
        vm.onInsertToken(MathKeyToken.Digit('1')) // modifies to "cos(2*x)1" (user-edited)
        val editedExpr = vm.uiState.value.seriesExpr
        vm.setSeriesMode(SeriesMode.FOURIER)
        assertNull(vm.uiState.value.result)
        assertEquals(editedExpr, vm.uiState.value.seriesExpr)
        assertEquals("pi", vm.uiState.value.seriesParam) // untouched default updated to Fourier default

        // Tangent/Area: untouched default switches cleanly & clears result
        vm.selectTool(ToolId.TANGENT_AREA)
        vm.openFieldEditor(ActiveEditorField.TanAreaF, "")
        vm.onClearEditor()
        vm.computeCurrentTool(bridge, "pt-BR")
        assertNotNull(vm.uiState.value.result)
        vm.setTangentAreaMode(TangentAreaMode.AREA)
        assertNull(vm.uiState.value.result)
        assertEquals("x", vm.uiState.value.tanAreaF)

        // ODE: user-edited expression preserved across op switch & result cleared
        vm.selectTool(ToolId.ODE_TRANSFORMS)
        vm.openFieldEditor(ActiveEditorField.OdeExpr, "")
        vm.onClearEditor()
        vm.computeCurrentTool(bridge, "en")
        assertNotNull(vm.uiState.value.result)
        vm.openFieldEditor(ActiveEditorField.OdeExpr, "sin(3*t)")
        vm.onInsertToken(MathKeyToken.Digit('1'))
        val editedOde = vm.uiState.value.odeExpr
        vm.selectOdeOp("laplace")
        assertNull(vm.uiState.value.result)
        assertEquals(editedOde, vm.uiState.value.odeExpr)

        // Matrix & Units category switches clear result
        vm.selectTool(ToolId.MATRIX)
        vm.openFieldEditor(ActiveEditorField.MatrixCell(0, 0), "")
        vm.onClearEditor()
        vm.computeCurrentTool(bridge, "en")
        assertNotNull(vm.uiState.value.result)
        vm.selectMatrixOp("inv")
        assertNull(vm.uiState.value.result)

        vm.selectTool(ToolId.UNITS)
        vm.appendUnitDigit("AC")
        vm.appendUnitDigit("-")
        vm.computeCurrentTool(bridge, "en")
        assertNotNull(vm.uiState.value.result)
        vm.selectUnitCategory(UnitCategory.SPEED)
        assertNull(vm.uiState.value.result)
    }

    @Test
    fun practiceGenerationFailureExposesLocalizedErrorWithZeroArabic() {
        val vm = ToolsViewModel()
        vm.applyPracticeGenerationResult(
            res = SympyResult(ok = false, error = true, errorMessage = "خطأ في التوليد"),
            requestedTopic = "diff",
            lang = "pt-BR"
        )
        val errPt = vm.uiState.value.practiceError
        assertNotNull(errPt)
        assertTrue(errPt!!.isNotBlank())
        assertFalse("Arabic leaked in practiceError", arabicRegex.containsMatchIn(errPt))
        assertEquals("", vm.uiState.value.practiceProblemExpr)

        vm.applyPracticeGenerationResult(
            res = SympyResult(ok = true, problem = "Differentiate", expr = "x^2", topic = "diff"),
            requestedTopic = "diff",
            lang = "en"
        )
        assertNull(vm.uiState.value.practiceError)
        assertEquals("x^2", vm.uiState.value.practiceProblemExpr)
    }

    @Test
    fun toolHubCardHeightScalesWithMathAndSystemFontScalesWithoutClipping() {
        val compact = computeToolHubCardHeightDp(
            cardPaddingDp = 14f,
            titleLineHeightSp = 20f * 0.85f,
            subtitleLineHeightSp = 17f * 0.85f,
            mathFontScale = 0.85f,
            systemFontScale = 0.85f
        )
        val default = computeToolHubCardHeightDp(
            cardPaddingDp = 14f,
            titleLineHeightSp = 20f,
            subtitleLineHeightSp = 17f,
            mathFontScale = 1.0f,
            systemFontScale = 1.0f
        )
        val largeMath = computeToolHubCardHeightDp(
            cardPaddingDp = 14f,
            titleLineHeightSp = 20f * 1.30f,
            subtitleLineHeightSp = 17f * 1.30f,
            mathFontScale = 1.30f,
            systemFontScale = 1.0f
        )
        val largeSystem = computeToolHubCardHeightDp(
            cardPaddingDp = 14f,
            titleLineHeightSp = 20f * 1.30f,
            subtitleLineHeightSp = 17f * 1.30f,
            mathFontScale = 1.30f,
            systemFontScale = 1.5f
        )

        assertTrue("Compact height must respect 126dp floor: $compact", compact >= 126f)
        assertTrue("Default height ($default) must exceed compact ($compact)", default > compact)
        assertTrue("Large math height ($largeMath) must exceed default ($default)", largeMath > default)
        assertTrue("Large system font height ($largeSystem) must exceed large math ($largeMath)", largeSystem > largeMath)

        // Verify non-clipping room: 28dp padding + 38dp icon + 10dp spacer + 2dp gap + 1 title line + 2 subtitle lines
        val minRequiredDefault = 28f + 38f + 10f + 2f + 20f + 2f * 17f
        assertTrue("Default height ($default) must fit title + 2-line subtitle ($minRequiredDefault)", default >= minRequiredDefault)
        val minRequiredLargeSystem = 28f + 38f + 10f + 2f + (20f * 1.30f * 1.5f) + 2f * (17f * 1.30f * 1.5f)
        assertTrue("Large system height ($largeSystem) must fit scaled content ($minRequiredLargeSystem)", largeSystem >= minRequiredLargeSystem)
    }

    @Test
    fun toolsHubGridKeysAreUniqueAcrossHeadersAndTools() {
        val keys = mutableListOf("search", "empty")
        ToolCategory.entries.forEach { cat -> keys.add("header_${cat.name}") }
        ToolsCatalog.allTools.forEach { tool -> keys.add(tool.id.name) }
        assertEquals("All LazyVerticalGrid item keys must be unique", keys.size, keys.toSet().size)
    }

    @Test
    fun practiceHintRevealAndStepsPayloadBuildersMatchApiContracts() {
        val hint = ToolsPayloadBuilder.buildPracticeHint("diff", "x^2*sin(x)")
        assertEquals("practice_hint", hint.kind)
        assertEquals("diff", hint.a)
        assertEquals("x^2*sin(x)", hint.b)

        val reveal = ToolsPayloadBuilder.buildPracticeReveal("solve", "x**2 - 1")
        assertEquals("practice_reveal", reveal.kind)
        assertEquals("solve", reveal.a)
        assertEquals("x**2 - 1", reveal.b)

        val diffSteps = ToolsPayloadBuilder.buildPracticeSteps("diff", "3*x^2")
        assertEquals("diff", diffSteps.kind)
        assertEquals("3*x^2", diffSteps.a)
        assertEquals("1", diffSteps.b)

        val intSteps = ToolsPayloadBuilder.buildPracticeSteps("int", "x*e^x")
        assertEquals("int", intSteps.kind)
        assertEquals("x*e^x", intSteps.a)

        val limSteps = ToolsPayloadBuilder.buildPracticeSteps("limit", "(x^2-4)/(x-2)@2")
        assertEquals("limit", limSteps.kind)
        assertEquals("(x^2-4)/(x-2)", limSteps.a)
        assertEquals("2", limSteps.b)

        val solveSteps = ToolsPayloadBuilder.buildPracticeSteps("solve", "x**2 - x - 6")
        assertEquals("solve", solveSteps.kind)
        assertEquals("x**2 - x - 6 = 0", solveSteps.a)
    }
}
