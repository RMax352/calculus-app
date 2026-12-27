package com.ahmed.calculus.core.expr

import com.ahmed.calculus.core.i18n.MathSpeechFormatter

class ExprBuffer {
    private var nextSlotCounter = 1
    private val slotRegistry = mutableMapOf<String, Slot>()

    val root: Slot = Slot("root").also { slotRegistry[it.id] = it }
    var cursor: Cursor = Cursor(root.id, 0)
        private set

    private fun newSlot(): Slot {
        val id = "s${nextSlotCounter++}"
        return Slot(id).also { slotRegistry[id] = it }
    }

    private fun currentSlot(): Slot = slotRegistry[cursor.slotId] ?: root

    fun isEmpty(): Boolean = root.nodes.isEmpty()

    fun clear() {
        root.nodes.clear()
        slotRegistry.clear()
        slotRegistry[root.id] = root
        nextSlotCounter = 1
        cursor = Cursor(root.id, 0)
    }

    // -------------------------------------------------------------------------
    // Token dispatch & insertion
    // -------------------------------------------------------------------------

    fun insertToken(token: MathKeyToken) {
        when (token) {
            is MathKeyToken.Digit -> insertDigit(token.ch)
            is MathKeyToken.Variable -> insertVar(token.name)
            is MathKeyToken.Constant -> insertConst(token.kind)
            is MathKeyToken.Operator -> insertOperator(token.kind)
            is MathKeyToken.Paren -> insertParen(token.open)
            is MathKeyToken.Function -> insertFunction(token.name)
            is MathKeyToken.Fraction -> insertFraction()
            is MathKeyToken.Power -> insertPower()
            is MathKeyToken.PowerWithExponent -> insertPowerWithExponent(token.exponent)
            is MathKeyToken.Sqrt -> insertSqrt(token.withIndex)
            is MathKeyToken.LogBase -> insertLogBase()
            is MathKeyToken.Derivative -> insertDeriv(token.variable)
            is MathKeyToken.Integral -> insertIntegral(token.definite, token.variable)
            is MathKeyToken.Limit -> insertLimit(token.variable)
            is MathKeyToken.Sum -> insertSum(token.variable)
            is MathKeyToken.ParensPair -> insertParensPair()
            is MathKeyToken.MoveLeft -> moveLeft()
            is MathKeyToken.MoveRight -> moveRight()
            is MathKeyToken.MoveUp -> moveUp()
            is MathKeyToken.MoveDown -> moveDown()
            is MathKeyToken.Backspace -> backspace()
            is MathKeyToken.Clear -> clear()
        }
    }

    fun insertDigit(ch: Char) {
        require(ch in '0'..'9' || ch == '.') { "Invalid digit character: $ch" }
        val slot = currentSlot()
        val idx = cursor.index.coerceIn(0, slot.nodes.size)
        if (ch == '.') {
            // Prevent multiple decimal points inside the same numeric literal.
            var scan = idx - 1
            while (scan >= 0) {
                val n = slot.nodes[scan]
                if (n is MathNode.Digit) {
                    if (n.ch == '.') return
                    scan--
                } else {
                    break
                }
            }
            var fwd = idx
            while (fwd < slot.nodes.size) {
                val n = slot.nodes[fwd]
                if (n is MathNode.Digit) {
                    if (n.ch == '.') return
                    fwd++
                } else {
                    break
                }
            }
        }
        slot.nodes.add(idx, MathNode.Digit(ch))
        cursor = Cursor(slot.id, idx + 1)
    }

    fun insertVar(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        insertLeaf(MathNode.Var(clean))
    }

    fun insertConst(kind: ConstKind) {
        insertLeaf(MathNode.Const(kind))
    }

    fun insertOperator(op: OpKind) {
        insertLeaf(MathNode.Op(op))
    }

    fun insertParen(open: Boolean) {
        insertLeaf(MathNode.Paren(open))
    }

    fun insertParensPair() {
        val slot = currentSlot()
        val idx = cursor.index.coerceIn(0, slot.nodes.size)
        slot.nodes.add(idx, MathNode.Paren(true))
        slot.nodes.add(idx + 1, MathNode.Paren(false))
        cursor = Cursor(slot.id, idx + 1)
    }

    fun insertFunction(name: String) {
        val argSlot = newSlot()
        val node = MathNode.Func(name.trim(), argSlot)
        insertStructural(node, argSlot)
    }

    fun insertFraction(absorbLeft: Boolean = false) {
        val slot = currentSlot()
        val idx = cursor.index.coerceIn(0, slot.nodes.size)
        val numSlot = newSlot()
        val denSlot = newSlot()
        if (absorbLeft && idx > 0) {
            val absorbed = extractPrecedingOperand(slot, idx, allowPow = true)
            if (absorbed != null) {
                val (startIdx, nodes) = absorbed
                numSlot.nodes.addAll(stripOuterParens(nodes))
                val frac = MathNode.Frac(numSlot, denSlot)
                slot.nodes.add(startIdx, frac)
                cursor = Cursor(denSlot.id, 0)
                return
            }
        }
        val frac = MathNode.Frac(numSlot, denSlot)
        slot.nodes.add(idx, frac)
        cursor = Cursor(numSlot.id, 0)
    }

    fun insertPower(absorbLeft: Boolean = true) {
        val slot = currentSlot()
        val idx = cursor.index.coerceIn(0, slot.nodes.size)
        val baseSlot = newSlot()
        val expSlot = newSlot()
        if (absorbLeft && idx > 0) {
            val absorbed = extractPrecedingOperand(slot, idx)
            if (absorbed != null) {
                val (startIdx, nodes) = absorbed
                baseSlot.nodes.addAll(stripOuterParens(nodes))
                val pow = MathNode.Pow(baseSlot, expSlot)
                slot.nodes.add(startIdx, pow)
                cursor = Cursor(expSlot.id, 0)
                return
            }
        }
        val pow = MathNode.Pow(baseSlot, expSlot)
        slot.nodes.add(idx, pow)
        cursor = Cursor(baseSlot.id, 0)
    }

    fun insertPowerWithExponent(exponent: String, absorbLeft: Boolean = true) {
        val cleanExp = exponent.trim()
        require(cleanExp.isNotEmpty() && cleanExp.all { it in '0'..'9' || it == '.' }) {
            "Invalid preset exponent: $exponent"
        }
        val slot = currentSlot()
        val idx = cursor.index.coerceIn(0, slot.nodes.size)
        val baseSlot = newSlot()
        val expSlot = newSlot()
        for (ch in cleanExp) {
            expSlot.nodes.add(MathNode.Digit(ch))
        }
        if (absorbLeft && idx > 0) {
            val absorbed = extractPrecedingOperand(slot, idx)
            if (absorbed != null) {
                val (startIdx, nodes) = absorbed
                baseSlot.nodes.addAll(stripOuterParens(nodes))
                val pow = MathNode.Pow(baseSlot, expSlot)
                slot.nodes.add(startIdx, pow)
                cursor = Cursor(slot.id, startIdx + 1)
                return
            }
        }
        val pow = MathNode.Pow(baseSlot, expSlot)
        slot.nodes.add(idx, pow)
        cursor = Cursor(baseSlot.id, 0)
    }

    fun insertSqrt(withIndex: Boolean = false) {
        val indexSlot = if (withIndex) newSlot() else null
        val radSlot = newSlot()
        val node = MathNode.Sqrt(indexSlot, radSlot)
        insertStructural(node, indexSlot ?: radSlot)
    }

    fun insertLogBase() {
        val baseSlot = newSlot()
        val argSlot = newSlot()
        val node = MathNode.LogBase(baseSlot, argSlot)
        insertStructural(node, baseSlot)
    }

    fun insertDeriv(variable: String = "x") {
        val bodySlot = newSlot()
        val node = MathNode.Deriv(variable, bodySlot)
        insertStructural(node, bodySlot)
    }

    fun insertIntegral(definite: Boolean = false, variable: String = "x") {
        val bodySlot = newSlot()
        val lowerSlot = if (definite) newSlot() else null
        val upperSlot = if (definite) newSlot() else null
        val node = MathNode.Integral(bodySlot, variable, lowerSlot, upperSlot)
        insertStructural(node, lowerSlot ?: bodySlot)
    }

    fun insertLimit(variable: String = "x") {
        val targetSlot = newSlot()
        val bodySlot = newSlot()
        val node = MathNode.Limit(variable, targetSlot, bodySlot)
        insertStructural(node, targetSlot)
    }

    fun insertSum(variable: String = "n") {
        val lowerSlot = newSlot()
        val upperSlot = newSlot()
        val bodySlot = newSlot()
        val node = MathNode.Sum(variable, lowerSlot, upperSlot, bodySlot)
        insertStructural(node, lowerSlot)
    }

    private fun insertLeaf(node: MathNode) {
        val slot = currentSlot()
        val idx = cursor.index.coerceIn(0, slot.nodes.size)
        slot.nodes.add(idx, node)
        cursor = Cursor(slot.id, idx + 1)
    }

    private fun insertStructural(node: MathNode, initialFocusSlot: Slot) {
        val slot = currentSlot()
        val idx = cursor.index.coerceIn(0, slot.nodes.size)
        slot.nodes.add(idx, node)
        cursor = Cursor(initialFocusSlot.id, 0)
    }

    /**
     * Extracts a contiguous operand immediately preceding [idx] in [slot] (for Pow/Frac absorption).
     */
    private fun extractPrecedingOperand(
        slot: Slot,
        idx: Int,
        allowPow: Boolean = false
    ): Pair<Int, List<MathNode>>? {
        if (idx <= 0) return null
        val prev = slot.nodes[idx - 1]
        return when (prev) {
            is MathNode.Digit -> {
                var start = idx - 1
                while (start > 0 && slot.nodes[start - 1] is MathNode.Digit) {
                    start--
                }
                val slice = slot.nodes.subList(start, idx).toList()
                slot.nodes.subList(start, idx).clear()
                start to slice
            }
            is MathNode.Paren -> {
                if (prev.open) return null
                var depth = 1
                var start = idx - 2
                while (start >= 0 && depth > 0) {
                    val n = slot.nodes[start]
                    if (n is MathNode.Paren) {
                        depth += if (n.open) -1 else 1
                    }
                    if (depth == 0) break
                    start--
                }
                if (depth != 0 || start < 0) return null
                val slice = slot.nodes.subList(start, idx).toList()
                slot.nodes.subList(start, idx).clear()
                start to slice
            }
            is MathNode.Bracket -> {
                if (prev.open) return null
                var depth = 1
                var start = idx - 2
                while (start >= 0 && depth > 0) {
                    val n = slot.nodes[start]
                    if (n is MathNode.Bracket) {
                        depth += if (n.open) -1 else 1
                    }
                    if (depth == 0) break
                    start--
                }
                if (depth != 0 || start < 0) return null
                val slice = slot.nodes.subList(start, idx).toList()
                slot.nodes.subList(start, idx).clear()
                start to slice
            }
            is MathNode.Var,
            is MathNode.Const,
            is MathNode.Func,
            is MathNode.Frac,
            is MathNode.Sqrt,
            is MathNode.LogBase -> {
                val removed = slot.nodes.removeAt(idx - 1)
                (idx - 1) to listOf(removed)
            }
            is MathNode.Pow -> {
                if (!allowPow) return null
                val removed = slot.nodes.removeAt(idx - 1)
                (idx - 1) to listOf(removed)
            }
            is MathNode.Op,
            is MathNode.Command,
            is MathNode.Deriv,
            is MathNode.Integral,
            is MathNode.Limit,
            is MathNode.Sum -> null
        }
    }

    // -------------------------------------------------------------------------
    // Cursor Navigation
    // -------------------------------------------------------------------------

    private data class ParentLink(
        val parentSlot: Slot,
        val parentNode: MathNode,
        val nodeIndex: Int,
        val childSlotIndex: Int
    )

    private fun findParent(targetSlotId: String, current: Slot = root): ParentLink? {
        for (i in current.nodes.indices) {
            val node = current.nodes[i]
            val children = node.childSlots()
            for (cIdx in children.indices) {
                val child = children[cIdx]
                if (child.id == targetSlotId) {
                    return ParentLink(current, node, i, cIdx)
                }
                val nested = findParent(targetSlotId, child)
                if (nested != null) return nested
            }
        }
        return null
    }

    fun moveLeft(): Boolean {
        val slot = currentSlot()
        val idx = cursor.index.coerceIn(0, slot.nodes.size)
        if (idx > 0) {
            val prev = slot.nodes[idx - 1]
            val children = prev.childSlots()
            if (children.isNotEmpty()) {
                val lastChild = children.last()
                cursor = Cursor(lastChild.id, lastChild.nodes.size)
            } else {
                cursor = Cursor(slot.id, idx - 1)
            }
            return true
        }
        val parent = findParent(slot.id) ?: return false
        val siblings = parent.parentNode.childSlots()
        return if (parent.childSlotIndex > 0) {
            val prevSibling = siblings[parent.childSlotIndex - 1]
            cursor = Cursor(prevSibling.id, prevSibling.nodes.size)
            true
        } else {
            cursor = Cursor(parent.parentSlot.id, parent.nodeIndex)
            true
        }
    }

    fun moveRight(): Boolean {
        val slot = currentSlot()
        val idx = cursor.index.coerceIn(0, slot.nodes.size)
        if (idx < slot.nodes.size) {
            val next = slot.nodes[idx]
            val children = next.childSlots()
            if (children.isNotEmpty()) {
                val firstChild = children.first()
                cursor = Cursor(firstChild.id, 0)
            } else {
                cursor = Cursor(slot.id, idx + 1)
            }
            return true
        }
        val parent = findParent(slot.id) ?: return false
        val siblings = parent.parentNode.childSlots()
        return if (parent.childSlotIndex < siblings.lastIndex) {
            val nextSibling = siblings[parent.childSlotIndex + 1]
            cursor = Cursor(nextSibling.id, 0)
            true
        } else {
            cursor = Cursor(parent.parentSlot.id, parent.nodeIndex + 1)
            true
        }
    }

    fun moveUp(): Boolean = moveVertical(up = true)

    fun moveDown(): Boolean = moveVertical(up = false)

    /**
     * Deterministic normalized horizontal cursor progress in `0f..1f` computed via
     * left-to-right AST leaf/slot traversal up to [cursor].
     */
    fun cursorProgress(): Float {
        if (root.nodes.isEmpty()) return 0f
        var totalUnits = 0
        var cursorUnits: Int? = null

        fun walkSlot(slot: Slot) {
            if (slot.nodes.isEmpty()) {
                if (cursor.slotId == slot.id) {
                    cursorUnits = totalUnits
                }
                totalUnits += 1
                return
            }
            for (i in slot.nodes.indices) {
                if (cursor.slotId == slot.id && cursor.index == i) {
                    cursorUnits = totalUnits
                }
                val node = slot.nodes[i]
                val children = node.childSlots()
                if (children.isEmpty()) {
                    totalUnits += 1
                } else {
                    // Opening structural boundary
                    totalUnits += 1
                    for (cIdx in children.indices) {
                        walkSlot(children[cIdx])
                        if (cIdx < children.lastIndex) {
                            // Separator between sibling child slots
                            totalUnits += 1
                        }
                    }
                    // Closing structural boundary
                    totalUnits += 1
                }
            }
            if (cursor.slotId == slot.id && cursor.index >= slot.nodes.size) {
                cursorUnits = totalUnits
            }
        }

        walkSlot(root)
        if (totalUnits <= 0) return 0f
        val found = cursorUnits ?: totalUnits
        return (found.toFloat() / totalUnits.toFloat()).coerceIn(0f, 1f)
    }

    private fun moveVertical(up: Boolean): Boolean {
        var curId = currentSlot().id
        while (true) {
            val parent = findParent(curId) ?: return false
            val targetSlot: Slot? = when (val n = parent.parentNode) {
                is MathNode.Frac -> when {
                    up && curId == n.den.id -> n.num
                    !up && curId == n.num.id -> n.den
                    else -> null
                }
                is MathNode.Pow -> when {
                    up && curId == n.base.id -> n.exp
                    !up && curId == n.exp.id -> n.base
                    else -> null
                }
                is MathNode.Integral -> when {
                    up && n.lower != null && n.upper != null && curId == n.lower.id -> n.upper
                    !up && n.lower != null && n.upper != null && curId == n.upper.id -> n.lower
                    else -> null
                }
                is MathNode.Sum -> when {
                    up && curId == n.lower.id -> n.upper
                    !up && curId == n.upper.id -> n.lower
                    else -> null
                }
                is MathNode.Limit -> when {
                    up && curId == n.target.id -> n.body
                    !up && curId == n.body.id -> n.target
                    else -> null
                }
                is MathNode.LogBase -> when {
                    up && curId == n.base.id -> n.arg
                    !up && curId == n.arg.id -> n.base
                    else -> null
                }
                else -> null
            }
            if (targetSlot != null) {
                val nextIdx = cursor.index.coerceIn(0, targetSlot.nodes.size)
                cursor = Cursor(targetSlot.id, nextIdx)
                return true
            }
            curId = parent.parentSlot.id
        }
    }

    // -------------------------------------------------------------------------
    // Structural Backspace & Delete
    // -------------------------------------------------------------------------

    fun backspace(): Boolean {
        val slot = currentSlot()
        val idx = cursor.index.coerceIn(0, slot.nodes.size)
        if (idx > 0) {
            val prev = slot.nodes[idx - 1]
            val children = prev.childSlots()
            if (children.isEmpty()) {
                slot.nodes.removeAt(idx - 1)
                cursor = Cursor(slot.id, idx - 1)
                return true
            }
            if (children.all { it.isEmpty() }) {
                removeNodeAndSlots(slot, idx - 1)
                cursor = Cursor(slot.id, idx - 1)
                return true
            }
            if (prev is MathNode.Pow && prev.exp.isEmpty()) {
                val baseNodes = unwrapNodePromotingSlots(slot, idx - 1, listOf(prev.base))
                cursor = Cursor(slot.id, idx - 1 + baseNodes.size)
                return true
            }
            // Step into the last non-empty child slot (or last child slot) for granular editing.
            val targetChild = children.lastOrNull { it.isNotEmpty() } ?: children.last()
            cursor = Cursor(targetChild.id, targetChild.nodes.size)
            return true
        }

        // idx == 0 inside a child slot
        val parent = findParent(slot.id) ?: return false
        val pNode = parent.parentNode
        val siblings = pNode.childSlots()
        if (parent.childSlotIndex > 0) {
            if (pNode is MathNode.Pow && slot.id == pNode.exp.id && slot.isEmpty()) {
                val baseNodes = unwrapNodePromotingSlots(parent.parentSlot, parent.nodeIndex, listOf(pNode.base))
                cursor = Cursor(parent.parentSlot.id, parent.nodeIndex + baseNodes.size)
                return true
            }
            val prevSibling = siblings[parent.childSlotIndex - 1]
            cursor = Cursor(prevSibling.id, prevSibling.nodes.size)
            return true
        }

        // idx == 0 in the FIRST child slot of pNode: unwrap or delete pNode atomically.
        val otherSlots = siblings.drop(1)
        if (otherSlots.all { it.isEmpty() }) {
            unwrapNodePromotingSlots(parent.parentSlot, parent.nodeIndex, listOf(slot))
            cursor = Cursor(parent.parentSlot.id, parent.nodeIndex)
            return true
        }
        // Other slots are non-empty: if first slot is empty (e.g., empty numerator with non-empty den), unwrap other slots cleanly.
        if (slot.isEmpty()) {
            unwrapNodePromotingSlots(parent.parentSlot, parent.nodeIndex, otherSlots)
            cursor = Cursor(parent.parentSlot.id, parent.nodeIndex)
            return true
        }
        cursor = Cursor(parent.parentSlot.id, parent.nodeIndex)
        return true
    }

    private fun unwrapNodePromotingSlots(
        parentSlot: Slot,
        nodeIndex: Int,
        promotedSlots: List<Slot>
    ): List<MathNode> {
        val removed = parentSlot.nodes.removeAt(nodeIndex)
        val promotedIds = promotedSlots.mapTo(HashSet()) { it.id }
        val promotedNodes = promotedSlots.flatMap { it.nodes }

        for (child in removed.childSlots()) {
            if (child.id !in promotedIds) {
                child.nodes.forEach(::unregisterNodeSlots)
            }
            slotRegistry.remove(child.id)
        }

        parentSlot.nodes.addAll(nodeIndex, promotedNodes)
        return promotedNodes
    }

    private fun removeNodeAndSlots(parentSlot: Slot, index: Int) {
        val removed = parentSlot.nodes.removeAt(index)
        unregisterNodeSlots(removed)
    }

    private fun unregisterNodeSlots(node: MathNode) {
        for (child in node.childSlots()) {
            child.nodes.forEach(::unregisterNodeSlots)
            slotRegistry.remove(child.id)
        }
    }

    // -------------------------------------------------------------------------
    // Expression Parsing (setExpression)
    // -------------------------------------------------------------------------

    fun setExpression(rawText: String) {
        clear()
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return

        // Top-level calculus phrases: d/dx (...), integral ... dx, lim x->a ..., sum n from a to b of ...
        MathExprSyntax.DERIVATIVE_CMD_REGEX
            .matchEntire(trimmed)?.let { m ->
                val v = m.groupValues[1]
                val body = (m.groupValues[2].ifEmpty { m.groupValues[3] }).trim()
                val bodySlot = newSlot()
                parseIntoSlot(body, bodySlot)
                root.nodes.add(MathNode.Deriv(v, bodySlot))
                cursor = Cursor(root.id, root.nodes.size)
                return
            }

        MathExprSyntax.DEFINITE_INTEGRAL_CMD_REGEX
            .matchEntire(trimmed)?.let { m ->
                val loSlot = newSlot()
                val hiSlot = newSlot()
                val bodySlot = newSlot()
                parseIntoSlot(m.groupValues[1].trim(), loSlot)
                parseIntoSlot(m.groupValues[2].trim(), hiSlot)
                parseIntoSlot(m.groupValues[3].trim(), bodySlot)
                root.nodes.add(MathNode.Integral(bodySlot, m.groupValues[4], loSlot, hiSlot))
                cursor = Cursor(root.id, root.nodes.size)
                return
            }

        MathExprSyntax.INDEFINITE_INTEGRAL_CMD_REGEX
            .matchEntire(trimmed)?.let { m ->
                val bodySlot = newSlot()
                parseIntoSlot(m.groupValues[1].trim(), bodySlot)
                root.nodes.add(MathNode.Integral(bodySlot, m.groupValues[2], null, null))
                cursor = Cursor(root.id, root.nodes.size)
                return
            }

        MathExprSyntax.LIMIT_CMD_REGEX
            .matchEntire(trimmed)?.let { m ->
                val targetSlot = newSlot()
                val bodySlot = newSlot()
                parseIntoSlot(m.groupValues[2].trim(), targetSlot)
                parseIntoSlot(m.groupValues[3].trim(), bodySlot)
                root.nodes.add(MathNode.Limit(m.groupValues[1], targetSlot, bodySlot))
                cursor = Cursor(root.id, root.nodes.size)
                return
            }

        MathExprSyntax.SUM_CMD_REGEX
            .matchEntire(trimmed)?.let { m ->
                val loSlot = newSlot()
                val hiSlot = newSlot()
                val bodySlot = newSlot()
                parseIntoSlot(m.groupValues[2].trim(), loSlot)
                parseIntoSlot(m.groupValues[3].trim(), hiSlot)
                parseIntoSlot(m.groupValues[4].trim(), bodySlot)
                root.nodes.add(MathNode.Sum(m.groupValues[1], loSlot, hiSlot, bodySlot))
                cursor = Cursor(root.id, root.nodes.size)
                return
            }

        MathExprSyntax.SYMBOLIC_CMD_REGEX.matchEntire(trimmed)?.let { m ->
            val cmdName = m.groupValues[1].lowercase()
            val bodySlot = newSlot()
            parseIntoSlot(m.groupValues[2].trim(), bodySlot)
            root.nodes.add(MathNode.Command(cmdName, bodySlot))
            cursor = Cursor(root.id, root.nodes.size)
            return
        }

        parseIntoSlot(trimmed, root)
        cursor = Cursor(root.id, root.nodes.size)
    }

    private fun parseIntoSlot(src: String, target: Slot) {
        val s = src.trim()
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            when {
                ch.isWhitespace() -> i++
                ch in '0'..'9' || ch == '.' -> {
                    target.nodes.add(MathNode.Digit(ch))
                    i++
                }
                ch == '+' -> {
                    target.nodes.add(MathNode.Op(OpKind.ADD))
                    i++
                }
                ch == '-' || ch == '−' -> {
                    target.nodes.add(MathNode.Op(OpKind.SUB))
                    i++
                }
                ch == '*' || ch == '×' || ch == '·' -> {
                    target.nodes.add(MathNode.Op(OpKind.MUL))
                    i++
                }
                ch == '/' -> {
                    val num = extractPrecedingOperand(target, target.nodes.size, allowPow = true)
                    if (num != null && i + 1 < s.length) {
                        val (denRaw, nextIdx) = readDivisorSlice(s, i + 1)
                        if (denRaw.isNotEmpty()) {
                            val numSlot = newSlot().apply { nodes.addAll(stripOuterParens(num.second)) }
                            val denSlot = newSlot()
                            val denUnwrapped = unwrapOuterParensString(denRaw)
                            parseIntoSlot(denUnwrapped, denSlot)
                            target.nodes.add(num.first, MathNode.Frac(numSlot, denSlot))
                            i = nextIdx
                        } else {
                            target.nodes.addAll(num.first, num.second)
                            target.nodes.add(MathNode.Op(OpKind.DIV))
                            i++
                        }
                    } else {
                        if (num != null) {
                            target.nodes.addAll(num.first, num.second)
                        }
                        target.nodes.add(MathNode.Op(OpKind.DIV))
                        i++
                    }
                }
                ch == '÷' -> {
                    target.nodes.add(MathNode.Op(OpKind.DIV))
                    i++
                }
                ch == '^' -> {
                    // Convert preceding atom + following group/atom into Pow node when possible
                    val base = extractPrecedingOperand(target, target.nodes.size)
                    if (base != null && i + 1 < s.length) {
                        val (expText, nextIdx) = readExponentSlice(s, i + 1)
                        val baseSlot = newSlot().apply { nodes.addAll(stripOuterParens(base.second)) }
                        val expSlot = newSlot()
                        parseIntoSlot(expText, expSlot)
                        target.nodes.add(base.first, MathNode.Pow(baseSlot, expSlot))
                        i = nextIdx
                    } else {
                        target.nodes.add(MathNode.Op(OpKind.POW))
                        i++
                    }
                }
                ch == '=' -> {
                    target.nodes.add(MathNode.Op(OpKind.EQ))
                    i++
                }
                ch == ',' -> {
                    target.nodes.add(MathNode.Op(OpKind.COMMA))
                    i++
                }
                ch == '!' -> {
                    target.nodes.add(MathNode.Op(OpKind.FACT))
                    i++
                }
                ch == '%' -> {
                    target.nodes.add(MathNode.Op(OpKind.PERCENT))
                    i++
                }
                ch == '\'' || ch == '′' -> {
                    target.nodes.add(MathNode.Op(OpKind.PRIME))
                    i++
                }
                ch == '(' -> {
                    val closeIdx = findMatchingParen(s, i)
                    if (closeIdx > i) {
                        val inner = s.substring(i + 1, closeIdx)
                        if (isTopLevelFractionOnly(inner)) {
                            val tempSlot = Slot("__tmp__")
                            parseIntoSlot(inner, tempSlot)
                            if (tempSlot.nodes.size == 1 && tempSlot.nodes[0] is MathNode.Frac) {
                                target.nodes.add(tempSlot.nodes[0])
                                i = closeIdx + 1
                                continue
                            } else {
                                target.nodes.add(MathNode.Paren(true))
                                target.nodes.addAll(tempSlot.nodes)
                                target.nodes.add(MathNode.Paren(false))
                                i = closeIdx + 1
                                continue
                            }
                        }
                    }
                    target.nodes.add(MathNode.Paren(true))
                    i++
                }
                ch == ')' -> {
                    target.nodes.add(MathNode.Paren(false))
                    i++
                }
                ch == '[' -> {
                    target.nodes.add(MathNode.Bracket(true))
                    i++
                }
                ch == ']' -> {
                    target.nodes.add(MathNode.Bracket(false))
                    i++
                }
                ch == 'π' -> {
                    target.nodes.add(MathNode.Const(ConstKind.PI))
                    i++
                }
                ch == '∞' -> {
                    target.nodes.add(MathNode.Const(ConstKind.INF))
                    i++
                }
                ch == 'θ' -> {
                    target.nodes.add(MathNode.Var("theta"))
                    i++
                }
                ch == '√' -> {
                    if (i + 1 < s.length && s[i + 1] == '(') {
                        val endParen = findMatchingParen(s, i + 1)
                        val inner = if (endParen > i + 1) s.substring(i + 2, endParen) else s.substring(i + 2)
                        val radSlot = newSlot()
                        parseIntoSlot(inner, radSlot)
                        target.nodes.add(MathNode.Sqrt(null, radSlot))
                        i = if (endParen > i + 1) endParen + 1 else s.length
                    } else {
                        val radSlot = newSlot()
                        target.nodes.add(MathNode.Sqrt(null, radSlot))
                        i++
                    }
                }
                ch.isLetter() -> {
                    var end = i + 1
                    while (end < s.length && (s[end].isLetterOrDigit() || s[end] == '_')) {
                        end++
                    }
                    val word = s.substring(i, end)
                    val lower = word.lowercase()
                    if (end < s.length && s[end] == '(') {
                        val closeIdx = findMatchingParen(s, end)
                        val inner = if (closeIdx > end) s.substring(end + 1, closeIdx) else s.substring(end + 1)
                        val nextAfterCall = if (closeIdx > end) closeIdx + 1 else s.length
                        when {
                            lower == "root" -> {
                                val args = splitTopLevelArgs(inner)
                                if (args.size == 2) {
                                    val radSlot = newSlot()
                                    val idxSlot = newSlot()
                                    parseIntoSlot(args[0], radSlot)
                                    parseIntoSlot(args[1], idxSlot)
                                    target.nodes.add(MathNode.Sqrt(idxSlot, radSlot))
                                } else {
                                    val radSlot = newSlot()
                                    parseIntoSlot(inner, radSlot)
                                    target.nodes.add(MathNode.Sqrt(null, radSlot))
                                }
                                i = nextAfterCall
                            }
                            lower == "diff" -> {
                                val args = splitTopLevelArgs(inner)
                                if (args.size >= 2) {
                                    val bodySlot = newSlot()
                                    parseIntoSlot(args[0], bodySlot)
                                    val variable = args[1].trim().ifEmpty { "x" }
                                    target.nodes.add(MathNode.Deriv(variable, bodySlot))
                                } else {
                                    val argSlot = newSlot()
                                    parseIntoSlot(inner, argSlot)
                                    target.nodes.add(MathNode.Func(lower, argSlot))
                                }
                                i = nextAfterCall
                            }
                            lower == "integral" -> {
                                val args = splitTopLevelArgs(inner)
                                if (args.size == 2) {
                                    val bodySlot = newSlot()
                                    parseIntoSlot(args[0], bodySlot)
                                    val spec = args[1].trim()
                                    if (isWrappedInMatchingParens(spec)) {
                                        val tupleParts = splitTopLevelArgs(spec.substring(1, spec.length - 1))
                                        if (tupleParts.size == 3) {
                                            val variable = tupleParts[0].trim().ifEmpty { "x" }
                                            val loSlot = newSlot()
                                            val hiSlot = newSlot()
                                            parseIntoSlot(tupleParts[1], loSlot)
                                            parseIntoSlot(tupleParts[2], hiSlot)
                                            target.nodes.add(MathNode.Integral(bodySlot, variable, loSlot, hiSlot))
                                        } else {
                                            target.nodes.add(MathNode.Integral(bodySlot, spec.ifEmpty { "x" }, null, null))
                                        }
                                    } else {
                                        target.nodes.add(MathNode.Integral(bodySlot, spec.ifEmpty { "x" }, null, null))
                                    }
                                } else if (args.size == 4) {
                                    val bodySlot = newSlot()
                                    val loSlot = newSlot()
                                    val hiSlot = newSlot()
                                    parseIntoSlot(args[0], bodySlot)
                                    val variable = args[1].trim().ifEmpty { "x" }
                                    parseIntoSlot(args[2], loSlot)
                                    parseIntoSlot(args[3], hiSlot)
                                    target.nodes.add(MathNode.Integral(bodySlot, variable, loSlot, hiSlot))
                                } else {
                                    val argSlot = newSlot()
                                    parseIntoSlot(inner, argSlot)
                                    target.nodes.add(MathNode.Func(lower, argSlot))
                                }
                                i = nextAfterCall
                            }
                            lower == "limit" -> {
                                val args = splitTopLevelArgs(inner)
                                if (args.size == 3) {
                                    val bodySlot = newSlot()
                                    val targetSlot = newSlot()
                                    parseIntoSlot(args[0], bodySlot)
                                    val variable = args[1].trim().ifEmpty { "x" }
                                    parseIntoSlot(args[2], targetSlot)
                                    target.nodes.add(MathNode.Limit(variable, targetSlot, bodySlot))
                                } else {
                                    val argSlot = newSlot()
                                    parseIntoSlot(inner, argSlot)
                                    target.nodes.add(MathNode.Func(lower, argSlot))
                                }
                                i = nextAfterCall
                            }
                            lower == "sum" -> {
                                val args = splitTopLevelArgs(inner)
                                if (args.size == 4) {
                                    val bodySlot = newSlot()
                                    val loSlot = newSlot()
                                    val hiSlot = newSlot()
                                    parseIntoSlot(args[0], bodySlot)
                                    val variable = args[1].trim().ifEmpty { "n" }
                                    parseIntoSlot(args[2], loSlot)
                                    parseIntoSlot(args[3], hiSlot)
                                    target.nodes.add(MathNode.Sum(variable, loSlot, hiSlot, bodySlot))
                                } else if (args.size == 2 && isWrappedInMatchingParens(args[1].trim())) {
                                    val spec = args[1].trim()
                                    val tupleParts = splitTopLevelArgs(spec.substring(1, spec.length - 1))
                                    if (tupleParts.size == 3) {
                                        val bodySlot = newSlot()
                                        val loSlot = newSlot()
                                        val hiSlot = newSlot()
                                        parseIntoSlot(args[0], bodySlot)
                                        val variable = tupleParts[0].trim().ifEmpty { "n" }
                                        parseIntoSlot(tupleParts[1], loSlot)
                                        parseIntoSlot(tupleParts[2], hiSlot)
                                        target.nodes.add(MathNode.Sum(variable, loSlot, hiSlot, bodySlot))
                                    } else {
                                        val argSlot = newSlot()
                                        parseIntoSlot(inner, argSlot)
                                        target.nodes.add(MathNode.Func(lower, argSlot))
                                    }
                                } else {
                                    val argSlot = newSlot()
                                    parseIntoSlot(inner, argSlot)
                                    target.nodes.add(MathNode.Func(lower, argSlot))
                                }
                                i = nextAfterCall
                            }
                            lower == "log" -> {
                                val args = splitTopLevelArgs(inner)
                                if (args.size == 2) {
                                    val argSlot = newSlot()
                                    val baseSlot = newSlot()
                                    parseIntoSlot(args[0], argSlot)
                                    parseIntoSlot(args[1], baseSlot)
                                    target.nodes.add(MathNode.LogBase(baseSlot, argSlot))
                                } else {
                                    val argSlot = newSlot()
                                    parseIntoSlot(inner, argSlot)
                                    target.nodes.add(MathNode.Func(lower, argSlot))
                                }
                                i = nextAfterCall
                            }
                            lower in KNOWN_FUNCS -> {
                                val argSlot = newSlot()
                                parseIntoSlot(inner, argSlot)
                                if (lower == "sqrt") {
                                    target.nodes.add(MathNode.Sqrt(null, argSlot))
                                } else {
                                    target.nodes.add(MathNode.Func(lower, argSlot))
                                }
                                i = nextAfterCall
                            }
                            else -> {
                                parseIdentifierWord(word, lower, target)
                                i = end
                            }
                        }
                    } else {
                        parseIdentifierWord(word, lower, target)
                        i = end
                    }
                }
                else -> i++
            }
        }
    }

    private fun parseIdentifierWord(word: String, lower: String, target: Slot) {
        when (lower) {
            "pi" -> target.nodes.add(MathNode.Const(ConstKind.PI))
            "e" -> target.nodes.add(MathNode.Const(ConstKind.E))
            "oo", "inf" -> target.nodes.add(MathNode.Const(ConstKind.INF))
            "ans" -> target.nodes.add(MathNode.Const(ConstKind.ANS))
            "theta", "phi", "rho", "alpha", "beta", "gamma", "omega", "lambda", "mu", "sigma", "tau" ->
                target.nodes.add(MathNode.Var(lower))
            else -> {
                if (word.length == 1) {
                    target.nodes.add(MathNode.Var(word))
                } else {
                    // Split implicit multi-variable letters like "xy" -> x, y
                    for (c in word) {
                        target.nodes.add(MathNode.Var(c.toString()))
                    }
                }
            }
        }
    }

    private fun readExponentSlice(s: String, start: Int): Pair<String, Int> {
        var i = start
        while (i < s.length && s[i].isWhitespace()) i++
        if (i >= s.length) return "" to i

        val (rawSlice, afterAtom, isParenthesized) = readPrimaryExponentAtom(s, i)
        var scan = afterAtom
        while (scan < s.length && s[scan].isWhitespace()) scan++
        if (scan < s.length && s[scan] == '^') {
            val (chainedExp, chainedEnd) = readExponentSlice(s, scan + 1)
            return "$rawSlice^$chainedExp" to chainedEnd
        }
        val unwrapped = if (isParenthesized && rawSlice.length >= 2 && rawSlice.first() == '(' && rawSlice.last() == ')') {
            rawSlice.substring(1, rawSlice.length - 1)
        } else if (isParenthesized && rawSlice.startsWith("(")) {
            rawSlice.substring(1)
        } else {
            rawSlice
        }
        return unwrapped to afterAtom
    }

    private fun readPrimaryExponentAtom(s: String, i: Int): Triple<String, Int, Boolean> {
        if (s[i] == '(') {
            val end = findMatchingParen(s, i)
            return if (end > i) {
                Triple(s.substring(i, end + 1), end + 1, true)
            } else {
                Triple(s.substring(i), s.length, true)
            }
        }
        if ((s[i] == '-' || s[i] == '−') && i + 1 < s.length) {
            var j = i + 1
            if (s[j] == '(') {
                val end = findMatchingParen(s, j)
                j = if (end > j) end + 1 else s.length
            } else {
                while (j < s.length && (s[j].isLetterOrDigit() || s[j] == '.' || s[j] == '_')) j++
                if (j < s.length && s[j] == '(') {
                    val end = findMatchingParen(s, j)
                    j = if (end > j) end + 1 else s.length
                }
            }
            return Triple(s.substring(i, j), j, false)
        }
        var j = i
        if (s[j] == 'π' || s[j] == '∞' || s[j] == 'θ') {
            j++
        } else if (s[j] == '√') {
            j++
            if (j < s.length && s[j] == '(') {
                val end = findMatchingParen(s, j)
                j = if (end > j) end + 1 else s.length
            }
        } else {
            while (j < s.length && (s[j].isLetterOrDigit() || s[j] == '.' || s[j] == '_')) j++
            if (j < s.length && s[j] == '(') {
                val end = findMatchingParen(s, j)
                j = if (end > j) end + 1 else s.length
            }
        }
        return Triple(s.substring(i, j), j, false)
    }

    private fun readDivisorSlice(s: String, start: Int): Pair<String, Int> {
        var i = start
        while (i < s.length && s[i].isWhitespace()) i++
        if (i >= s.length) return "" to i

        var j = i
        if ((s[j] == '-' || s[j] == '−') && j + 1 < s.length) {
            j++
            while (j < s.length && s[j].isWhitespace()) j++
            if (j >= s.length) return "" to i
        }

        when {
            s[j] == '(' -> {
                val end = findMatchingParen(s, j)
                j = if (end > j) end + 1 else s.length
            }
            s[j] == '[' -> {
                val end = findMatchingBracket(s, j)
                j = if (end > j) end + 1 else s.length
            }
            s[j] == '√' -> {
                j++
                if (j < s.length && s[j] == '(') {
                    val end = findMatchingParen(s, j)
                    j = if (end > j) end + 1 else s.length
                }
            }
            s[j] in '0'..'9' || s[j] == '.' -> {
                while (j < s.length && (s[j] in '0'..'9' || s[j] == '.')) j++
            }
            s[j].isLetter() -> {
                while (j < s.length && (s[j].isLetterOrDigit() || s[j] == '_')) j++
                if (j < s.length && s[j] == '(') {
                    val end = findMatchingParen(s, j)
                    j = if (end > j) end + 1 else s.length
                }
            }
            s[j] == 'π' || s[j] == '∞' || s[j] == 'θ' -> {
                j++
            }
            else -> return "" to i
        }

        // Consume postfix operators and exponent chains that bind tighter than '/'
        while (j < s.length) {
            var scan = j
            while (scan < s.length && s[scan].isWhitespace()) scan++
            if (scan >= s.length) break
            when (s[scan]) {
                '!', '%', '\'', '′' -> j = scan + 1
                '^' -> {
                    val (_, expEnd) = readExponentSlice(s, scan + 1)
                    if (expEnd <= scan + 1) break
                    j = expEnd
                }
                else -> break
            }
        }
        return s.substring(i, j).trim() to j
    }

    private fun isTopLevelFractionOnly(inner: String): Boolean {
        var parenDepth = 0
        var bracketDepth = 0
        var hasTopLevelSlash = false
        for (k in inner.indices) {
            when (inner[k]) {
                '(' -> parenDepth++
                ')' -> parenDepth--
                '[' -> bracketDepth++
                ']' -> bracketDepth--
                '/' -> if (parenDepth == 0 && bracketDepth == 0) hasTopLevelSlash = true
                '+', '-', '−', '*', '×', '·', '=', ',' -> {
                    if (parenDepth == 0 && bracketDepth == 0) return false
                }
            }
        }
        return hasTopLevelSlash
    }

    private fun splitTopLevelArgs(inner: String): List<String> {
        val result = mutableListOf<String>()
        var parenDepth = 0
        var bracketDepth = 0
        var start = 0
        for (k in inner.indices) {
            when (inner[k]) {
                '(' -> parenDepth++
                ')' -> parenDepth--
                '[' -> bracketDepth++
                ']' -> bracketDepth--
                ',' -> if (parenDepth == 0 && bracketDepth == 0) {
                    result.add(inner.substring(start, k).trim())
                    start = k + 1
                }
            }
        }
        result.add(inner.substring(start).trim())
        return result
    }

    private fun isWrappedInMatchingParens(nodes: List<MathNode>): Boolean {
        if (nodes.size < 2) return false
        val first = nodes.first()
        val last = nodes.last()
        if (first !is MathNode.Paren || !first.open || last !is MathNode.Paren || last.open) return false
        var depth = 0
        for (idx in nodes.indices) {
            val n = nodes[idx]
            if (n is MathNode.Paren) {
                depth += if (n.open) 1 else -1
                if (depth == 0 && idx < nodes.lastIndex) return false
            }
        }
        return depth == 0
    }

    private fun stripOuterParens(nodes: List<MathNode>): List<MathNode> {
        var current = nodes
        while (current.size > 2 && isWrappedInMatchingParens(current)) {
            current = current.subList(1, current.size - 1)
        }
        return current
    }

    private fun isWrappedInMatchingParens(expr: String): Boolean {
        if (expr.length < 2 || expr.first() != '(' || expr.last() != ')') return false
        return findMatchingParen(expr, 0) == expr.lastIndex
    }

    private fun unwrapOuterParensString(expr: String): String {
        var current = expr.trim()
        while (current.length > 2 && isWrappedInMatchingParens(current)) {
            current = current.substring(1, current.length - 1).trim()
        }
        return current
    }

    private fun findMatchingBracket(s: String, openIdx: Int): Int {
        var depth = 0
        for (k in openIdx until s.length) {
            when (s[k]) {
                '[' -> depth++
                ']' -> {
                    depth--
                    if (depth == 0) return k
                }
            }
        }
        return -1
    }

    private fun findMatchingParen(s: String, openIdx: Int): Int {
        var depth = 0
        for (k in openIdx until s.length) {
            when (s[k]) {
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth == 0) return k
                }
            }
        }
        return -1
    }

    // -------------------------------------------------------------------------
    // Deterministic Converters
    // -------------------------------------------------------------------------

    fun toLatex(showCursor: Boolean = true, cursorColorHex: String = "#FFA451"): String {
        val cursorTex = if (showCursor) "\\fgcolor{$cursorColorHex}{\\vert}" else ""
        return slotToLatex(root, showCursor, cursorTex, isRoot = true)
    }

    fun toSpokenText(isPortuguese: Boolean): String =
        MathSpeechFormatter.fromSlot(root, isPortuguese, isRoot = true)

    private fun slotToLatex(slot: Slot, showCursor: Boolean, cursorTex: String, isRoot: Boolean): String {
        val hasCursor = showCursor && cursor.slotId == slot.id
        if (slot.nodes.isEmpty()) {
            return when {
                hasCursor -> cursorTex
                isRoot -> ""
                else -> "\\square"
            }
        }
        val sb = StringBuilder()
        val cursorIdx = cursor.index.coerceIn(0, slot.nodes.size)
        for (i in slot.nodes.indices) {
            if (hasCursor && i == cursorIdx) {
                sb.append(cursorTex)
            }
            sb.append(nodeToLatex(slot.nodes[i], showCursor, cursorTex))
        }
        if (hasCursor && cursorIdx == slot.nodes.size) {
            sb.append(cursorTex)
        }
        return sb.toString()
    }

    private fun nodeToLatex(node: MathNode, showCursor: Boolean, cursorTex: String): String = when (node) {
        is MathNode.Digit -> node.ch.toString()
        is MathNode.Var -> when (node.name) {
            "theta" -> "\\theta "
            "phi" -> "\\phi "
            "rho" -> "\\rho "
            "alpha" -> "\\alpha "
            "beta" -> "\\beta "
            "gamma" -> "\\gamma "
            "omega" -> "\\omega "
            "lambda" -> "\\lambda "
            "mu" -> "\\mu "
            "sigma" -> "\\sigma "
            "tau" -> "\\tau "
            else -> node.name
        }
        is MathNode.Const -> node.symbol.latex
        is MathNode.Op -> node.kind.latex
        is MathNode.Paren -> if (node.open) "(" else ")"
        is MathNode.Bracket -> if (node.open) "[" else "]"
        is MathNode.Command -> {
            val bodyTex = slotToLatex(node.body, showCursor, cursorTex, isRoot = false)
            "\\operatorname{${node.name}}\\,$bodyTex"
        }
        is MathNode.Func -> {
            val inner = slotToLatex(node.arg, showCursor, cursorTex, isRoot = false)
            when (node.name) {
                "sqrt" -> "\\sqrt{$inner}"
                "abs" -> "\\left|$inner\\right|"
                "asin" -> "\\arcsin\\left($inner\\right)"
                "acos" -> "\\arccos\\left($inner\\right)"
                "atan" -> "\\arctan\\left($inner\\right)"
                "log2" -> "\\log_{2}\\left($inner\\right)"
                "log10" -> "\\log_{10}\\left($inner\\right)"
                "sin", "cos", "tan", "sinh", "cosh", "tanh", "ln", "log", "exp", "sec", "csc", "cot" ->
                    "\\${node.name}\\left($inner\\right)"
                else -> "\\operatorname{${node.name}}\\left($inner\\right)"
            }
        }
        is MathNode.Frac -> {
            val n = slotToLatex(node.num, showCursor, cursorTex, isRoot = false)
            val d = slotToLatex(node.den, showCursor, cursorTex, isRoot = false)
            "\\frac{$n}{$d}"
        }
        is MathNode.Pow -> {
            val baseTex = slotToLatex(node.base, showCursor, cursorTex, isRoot = false)
            val expTex = slotToLatex(node.exp, showCursor, cursorTex, isRoot = false)
            val alreadyWrapped = isWrappedInMatchingParens(node.base.nodes)
            val needsWrap = !alreadyWrapped && node.base.nodes.any {
                it is MathNode.Op || it is MathNode.Frac || it is MathNode.Pow
            }
            val wrappedBase = if (needsWrap) "\\left($baseTex\\right)" else "{$baseTex}"
            "$wrappedBase^{$expTex}"
        }
        is MathNode.Sqrt -> {
            val radTex = slotToLatex(node.radicand, showCursor, cursorTex, isRoot = false)
            if (node.index == null) {
                "\\sqrt{$radTex}"
            } else {
                val idxTex = slotToLatex(node.index, showCursor, cursorTex, isRoot = false)
                "\\sqrt[$idxTex]{$radTex}"
            }
        }
        is MathNode.LogBase -> {
            val baseTex = slotToLatex(node.base, showCursor, cursorTex, isRoot = false)
            val argTex = slotToLatex(node.arg, showCursor, cursorTex, isRoot = false)
            "\\log_{$baseTex}\\left($argTex\\right)"
        }
        is MathNode.Deriv -> {
            val bodyTex = slotToLatex(node.body, showCursor, cursorTex, isRoot = false)
            "\\frac{d}{d${node.variable}}\\left($bodyTex\\right)"
        }
        is MathNode.Integral -> {
            val bodyTex = slotToLatex(node.body, showCursor, cursorTex, isRoot = false)
            if (node.lower != null && node.upper != null) {
                val loTex = slotToLatex(node.lower, showCursor, cursorTex, isRoot = false)
                val hiTex = slotToLatex(node.upper, showCursor, cursorTex, isRoot = false)
                "\\int_{$loTex}^{$hiTex} $bodyTex\\,d${node.variable}"
            } else {
                "\\int $bodyTex\\,d${node.variable}"
            }
        }
        is MathNode.Limit -> {
            val targetTex = slotToLatex(node.target, showCursor, cursorTex, isRoot = false)
            val bodyTex = slotToLatex(node.body, showCursor, cursorTex, isRoot = false)
            "\\lim_{${node.variable} \\to $targetTex}\\left($bodyTex\\right)"
        }
        is MathNode.Sum -> {
            val loTex = slotToLatex(node.lower, showCursor, cursorTex, isRoot = false)
            val hiTex = slotToLatex(node.upper, showCursor, cursorTex, isRoot = false)
            val bodyTex = slotToLatex(node.body, showCursor, cursorTex, isRoot = false)
            "\\sum_{${node.variable}=$loTex}^{$hiTex} $bodyTex"
        }
    }

    /**
     * Emits an ASCII expression compatible with rust/calc-core, or null if the buffer is empty
     * or contains non-scalar / incomplete structural nodes.
     */
    fun toRustExpr(): String? {
        if (root.nodes.isEmpty()) return null
        return slotToRust(root)
    }

    private fun slotToRust(slot: Slot): String? {
        if (slot.nodes.isEmpty()) return null
        val sb = StringBuilder()
        for (node in slot.nodes) {
            val part = nodeToRust(node) ?: return null
            sb.append(part)
        }
        return sb.toString()
    }

    private fun nodeToRust(node: MathNode): String? = when (node) {
        is MathNode.Digit -> node.ch.toString()
        is MathNode.Var -> node.name
        is MathNode.Const -> when (node.symbol) {
            ConstKind.PI -> "pi"
            ConstKind.E -> "e"
            ConstKind.ANS -> "ans"
            ConstKind.INF -> null
        }
        is MathNode.Op -> when (node.kind) {
            OpKind.EQ, OpKind.COMMA, OpKind.PRIME -> null
            else -> node.kind.rustText
        }
        is MathNode.Paren -> if (node.open) "(" else ")"
        is MathNode.Func -> {
            val arg = slotToRust(node.arg) ?: return null
            "${node.name}($arg)"
        }
        is MathNode.Frac -> {
            val n = slotToRust(node.num) ?: return null
            val d = slotToRust(node.den) ?: return null
            "(($n)/($d))"
        }
        is MathNode.Pow -> {
            val b = slotToRust(node.base) ?: return null
            val e = slotToRust(node.exp) ?: return null
            "${wrapIfCompound(b)}^${wrapIfCompound(e)}"
        }
        is MathNode.Sqrt -> {
            val rad = slotToRust(node.radicand) ?: return null
            if (node.index == null) {
                "sqrt($rad)"
            } else {
                val idx = slotToRust(node.index) ?: return null
                "(${wrapIfCompound(rad)}^(1/${wrapIfCompound(idx)}))"
            }
        }
        is MathNode.LogBase -> {
            val base = slotToRust(node.base) ?: return null
            val arg = slotToRust(node.arg) ?: return null
            "log($arg,$base)"
        }
        is MathNode.Bracket,
        is MathNode.Command,
        is MathNode.Deriv,
        is MathNode.Integral,
        is MathNode.Limit,
        is MathNode.Sum -> null
    }

    fun toSympyCmd(): String {
        if (root.nodes.isEmpty()) return ""
        if (root.nodes.size == 1) {
            return when (val single = root.nodes[0]) {
                is MathNode.Deriv -> "d/d${single.variable} (${slotToSympy(single.body)})"
                is MathNode.Integral -> {
                    val body = slotToSympy(single.body)
                    if (single.lower != null && single.upper != null) {
                        val lo = slotToSympy(single.lower)
                        val hi = slotToSympy(single.upper)
                        "integral from $lo to $hi of $body d${single.variable}"
                    } else {
                        "integral $body d${single.variable}"
                    }
                }
                is MathNode.Limit -> {
                    val target = slotToSympy(single.target)
                    val body = slotToSympy(single.body)
                    "lim ${single.variable}->$target $body"
                }
                is MathNode.Sum -> {
                    val lo = slotToSympy(single.lower)
                    val hi = slotToSympy(single.upper)
                    val body = slotToSympy(single.body)
                    "sum ${single.variable} from $lo to $hi of $body"
                }
                else -> slotToSympy(root)
            }
        }
        return slotToSympy(root)
    }

    private fun slotToSympy(slot: Slot): String {
        if (slot.nodes.isEmpty()) return ""
        val sb = StringBuilder()
        for (node in slot.nodes) {
            sb.append(nodeToSympy(node))
        }
        return sb.toString()
    }

    private fun nodeToSympy(node: MathNode): String = when (node) {
        is MathNode.Digit -> node.ch.toString()
        is MathNode.Var -> node.name
        is MathNode.Const -> node.symbol.sympyText
        is MathNode.Op -> node.kind.sympyText
        is MathNode.Paren -> if (node.open) "(" else ")"
        is MathNode.Bracket -> if (node.open) "[" else "]"
        is MathNode.Command -> "${node.name} ${slotToSympy(node.body)}"
        is MathNode.Func -> "${node.name}(${slotToSympy(node.arg)})"
        is MathNode.Frac -> "((${slotToSympy(node.num)})/(${slotToSympy(node.den)}))"
        is MathNode.Pow -> {
            val b = slotToSympy(node.base)
            val e = slotToSympy(node.exp)
            "${wrapIfCompound(b)}^${wrapIfCompound(e)}"
        }
        is MathNode.Sqrt -> {
            val rad = slotToSympy(node.radicand)
            if (node.index == null) {
                "sqrt($rad)"
            } else {
                val idx = slotToSympy(node.index)
                "root($rad,$idx)"
            }
        }
        is MathNode.LogBase -> {
            val base = slotToSympy(node.base)
            val arg = slotToSympy(node.arg)
            "log($arg,$base)"
        }
        is MathNode.Deriv -> "diff(${slotToSympy(node.body)},${node.variable})"
        is MathNode.Integral -> {
            val body = slotToSympy(node.body)
            if (node.lower != null && node.upper != null) {
                "integral(${body},(${node.variable},${slotToSympy(node.lower)},${slotToSympy(node.upper)}))"
            } else {
                "integral(${body},${node.variable})"
            }
        }
        is MathNode.Limit -> "limit(${slotToSympy(node.body)},${node.variable},${slotToSympy(node.target)})"
        is MathNode.Sum -> "sum(${slotToSympy(node.body)},${node.variable},${slotToSympy(node.lower)},${slotToSympy(node.upper)})"
    }

    private fun wrapIfCompound(expr: String): String {
        if (expr.isEmpty()) return "()"
        val simple = expr.all { it.isLetterOrDigit() || it == '_' || it == '.' }
        if (simple || isWrappedInMatchingParens(expr)) return expr
        return "($expr)"
    }

    companion object {
        private val KNOWN_FUNCS: Set<String> = MathFunctionRegistry.KNOWN_FUNCS

        fun toLatexDisplay(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return "\\square"
            return runCatching {
                val buf = ExprBuffer()
                buf.setExpression(trimmed)
                buf.toLatex(showCursor = false).ifBlank { "\\square" }
            }.getOrElse { trimmed }
        }

        fun toDisplayLatexAndSpoken(raw: String, isPortuguese: Boolean): Pair<String, String> {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) {
                return "\\square" to MathSpeechFormatter.fromLatex("\\square", isPortuguese)
            }
            return runCatching {
                val buf = ExprBuffer()
                buf.setExpression(trimmed)
                val latex = buf.toLatex(showCursor = false).ifBlank { "\\square" }
                val spoken = buf.toSpokenText(isPortuguese)
                latex to spoken
            }.getOrElse {
                trimmed to MathSpeechFormatter.fromLatex(trimmed, isPortuguese)
            }
        }
    }
}
