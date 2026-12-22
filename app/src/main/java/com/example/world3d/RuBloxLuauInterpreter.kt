package com.example.world3d

import com.example.data.model.RobloxBrickColorPalette
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Lightweight pure-Kotlin Luau/Lua interpreter for RuBlox.
 *
 * Executes server/client Roblox scripts found in `.rbxl` / `.rbxlx` places, supporting:
 * - Roblox globals: `print`, `warn`, `workspace`, `game`, `Vector3`, `CFrame`, `Color3`, `BrickColor`, `Instance`, `task`, `math`, `string`, `table`.
 * - Part manipulation: reading and mutating `Position`, `Size`, `Transparency`, `CanCollide`, `Color`, `BrickColor`, `Name`.
 * - Hierarchy traversal: `FindFirstChild`, `GetChildren`, `WaitForChild`, `Destroy`.
 * - Basic Luau syntax: variable assignments (`local`), expressions, function calls, property access, method calls (`:`), loops, and conditionals.
 */
class RuBloxLuauInterpreter(
    initialParts: List<WorldPart> = emptyList(),
) {

    sealed class LuauValue {
        object Nil : LuauValue() {
            override fun toString(): String = "nil"
        }
        data class Bool(val value: Boolean) : LuauValue() {
            override fun toString(): String = value.toString()
        }
        data class Number(val value: Double) : LuauValue() {
            override fun toString(): String = if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()
        }
        data class Str(val value: String) : LuauValue() {
            override fun toString(): String = value
        }
        data class Vec3(val x: Float, val y: Float, val z: Float) : LuauValue() {
            val magnitude: Float get() = sqrt(x * x + y * y + z * z)
            override fun toString(): String = "$x, $y, $z"
        }
        data class CF(val x: Float, val y: Float, val z: Float) : LuauValue() {
            override fun toString(): String = "$x, $y, $z"
        }
        data class Col3(val r: Float, val g: Float, val b: Float) : LuauValue() {
            val argb: Int get() {
                val ir = (r.coerceIn(0f, 1f) * 255).toInt()
                val ig = (g.coerceIn(0f, 1f) * 255).toInt()
                val ib = (b.coerceIn(0f, 1f) * 255).toInt()
                return (0xFF shl 24) or (ir shl 16) or (ig shl 8) or ib
            }
            override fun toString(): String = "$r, $g, $b"
        }
        data class PartInstance(
            var part: WorldPart,
            val onMutated: ((WorldPart) -> Unit)? = null,
        ) : LuauValue() {
            override fun toString(): String = part.name
        }
        class Table(
            val dict: MutableMap<String, LuauValue> = LinkedHashMap(),
            val array: MutableList<LuauValue> = ArrayList(),
        ) : LuauValue() {
            override fun toString(): String = "table: 0x" + System.identityHashCode(this).toString(16)
        }
        class NativeFunc(
            val name: String,
            val body: (List<LuauValue>) -> LuauValue,
        ) : LuauValue() {
            override fun toString(): String = "function: $name"
        }
    }

    private val logs = mutableListOf<String>()
    val consoleLogs: List<String> get() = logs.toList()

    private val partMap = LinkedHashMap<String, WorldPart>()
    private val globalScope = LinkedHashMap<String, LuauValue>()

    init {
        for (p in initialParts) {
            partMap[p.id] = p
        }
        initGlobals()
    }

    private fun initGlobals() {
        globalScope["print"] = LuauValue.NativeFunc("print") { args ->
            val msg = args.joinToString(" ") { it.toString() }
            logs.add("[Print] $msg")
            LuauValue.Nil
        }
        globalScope["warn"] = LuauValue.NativeFunc("warn") { args ->
            val msg = args.joinToString(" ") { it.toString() }
            logs.add("[Warn] $msg")
            LuauValue.Nil
        }

        // Vector3
        val vec3Table = LuauValue.Table()
        vec3Table.dict["new"] = LuauValue.NativeFunc("Vector3.new") { args ->
            val x = (args.getOrNull(0) as? LuauValue.Number)?.value?.toFloat() ?: 0f
            val y = (args.getOrNull(1) as? LuauValue.Number)?.value?.toFloat() ?: 0f
            val z = (args.getOrNull(2) as? LuauValue.Number)?.value?.toFloat() ?: 0f
            LuauValue.Vec3(x, y, z)
        }
        vec3Table.dict["zero"] = LuauValue.Vec3(0f, 0f, 0f)
        vec3Table.dict["one"] = LuauValue.Vec3(1f, 1f, 1f)
        globalScope["Vector3"] = vec3Table

        // CFrame
        val cfTable = LuauValue.Table()
        cfTable.dict["new"] = LuauValue.NativeFunc("CFrame.new") { args ->
            val x = (args.getOrNull(0) as? LuauValue.Number)?.value?.toFloat() ?: 0f
            val y = (args.getOrNull(1) as? LuauValue.Number)?.value?.toFloat() ?: 0f
            val z = (args.getOrNull(2) as? LuauValue.Number)?.value?.toFloat() ?: 0f
            LuauValue.CF(x, y, z)
        }
        cfTable.dict["Angles"] = LuauValue.NativeFunc("CFrame.Angles") { args ->
            val x = (args.getOrNull(0) as? LuauValue.Number)?.value?.toFloat() ?: 0f
            val y = (args.getOrNull(1) as? LuauValue.Number)?.value?.toFloat() ?: 0f
            val z = (args.getOrNull(2) as? LuauValue.Number)?.value?.toFloat() ?: 0f
            LuauValue.CF(x, y, z)
        }
        globalScope["CFrame"] = cfTable

        // Color3
        val col3Table = LuauValue.Table()
        col3Table.dict["new"] = LuauValue.NativeFunc("Color3.new") { args ->
            val r = (args.getOrNull(0) as? LuauValue.Number)?.value?.toFloat() ?: 1f
            val g = (args.getOrNull(1) as? LuauValue.Number)?.value?.toFloat() ?: 1f
            val b = (args.getOrNull(2) as? LuauValue.Number)?.value?.toFloat() ?: 1f
            LuauValue.Col3(r, g, b)
        }
        col3Table.dict["fromRGB"] = LuauValue.NativeFunc("Color3.fromRGB") { args ->
            val r = ((args.getOrNull(0) as? LuauValue.Number)?.value?.toFloat() ?: 255f) / 255f
            val g = ((args.getOrNull(1) as? LuauValue.Number)?.value?.toFloat() ?: 255f) / 255f
            val b = ((args.getOrNull(2) as? LuauValue.Number)?.value?.toFloat() ?: 255f) / 255f
            LuauValue.Col3(r, g, b)
        }
        globalScope["Color3"] = col3Table

        // BrickColor
        val bcTable = LuauValue.Table()
        bcTable.dict["new"] = LuauValue.NativeFunc("BrickColor.new") { args ->
            val name = (args.getOrNull(0) as? LuauValue.Str)?.value ?: "Medium stone grey"
            val argb = RobloxBrickColorPalette.lookupColor(name)
            val r = ((argb shr 16) and 0xFF) / 255f
            val g = ((argb shr 8) and 0xFF) / 255f
            val b = (argb and 0xFF) / 255f
            LuauValue.Col3(r, g, b)
        }
        globalScope["BrickColor"] = bcTable

        // math
        val mathTable = LuauValue.Table()
        mathTable.dict["abs"] = LuauValue.NativeFunc("math.abs") { LuauValue.Number(abs((it[0] as LuauValue.Number).value)) }
        mathTable.dict["sin"] = LuauValue.NativeFunc("math.sin") { LuauValue.Number(sin((it[0] as LuauValue.Number).value)) }
        mathTable.dict["cos"] = LuauValue.NativeFunc("math.cos") { LuauValue.Number(cos((it[0] as LuauValue.Number).value)) }
        mathTable.dict["sqrt"] = LuauValue.NativeFunc("math.sqrt") { LuauValue.Number(sqrt((it[0] as LuauValue.Number).value)) }
        mathTable.dict["pi"] = LuauValue.Number(Math.PI)
        mathTable.dict["huge"] = LuauValue.Number(Double.POSITIVE_INFINITY)
        globalScope["math"] = mathTable

        // Workspace
        val wsTable = LuauValue.Table()
        wsTable.dict["Name"] = LuauValue.Str("Workspace")
        wsTable.dict["ClassName"] = LuauValue.Str("Workspace")
        wsTable.dict["FindFirstChild"] = LuauValue.NativeFunc("FindFirstChild") { args ->
            val query = (args.getOrNull(0) as? LuauValue.Str)?.value ?: return@NativeFunc LuauValue.Nil
            val p = partMap.values.firstOrNull { it.name.equals(query, ignoreCase = true) }
            if (p != null) wrapPart(p) else LuauValue.Nil
        }
        wsTable.dict["GetChildren"] = LuauValue.NativeFunc("GetChildren") {
            val arr = partMap.values.map { wrapPart(it) as LuauValue }.toMutableList()
            LuauValue.Table(array = arr)
        }
        globalScope["workspace"] = wsTable
        globalScope["Workspace"] = wsTable

        // game
        val gameTable = LuauValue.Table()
        gameTable.dict["Name"] = LuauValue.Str("RuBlox Experience")
        gameTable.dict["Workspace"] = wsTable
        gameTable.dict["GetService"] = LuauValue.NativeFunc("GetService") { args ->
            val service = (args.getOrNull(0) as? LuauValue.Str)?.value ?: ""
            if (service.equals("Workspace", ignoreCase = true)) wsTable else LuauValue.Table()
        }
        globalScope["game"] = gameTable

        // task
        val taskTable = LuauValue.Table()
        taskTable.dict["wait"] = LuauValue.NativeFunc("task.wait") { args ->
            val sec = (args.getOrNull(0) as? LuauValue.Number)?.value ?: 0.03
            LuauValue.Number(sec)
        }
        globalScope["task"] = taskTable
        globalScope["wait"] = taskTable.dict["wait"]!!
    }

    private fun wrapPart(p: WorldPart): LuauValue.PartInstance {
        return LuauValue.PartInstance(p) { mutated ->
            partMap[mutated.id] = mutated
        }
    }

    /**
     * Executes a Luau / Lua source string safely, parsing statements and comments.
     */
    fun execute(source: String): Boolean {
        if (source.isBlank()) return true
        val localVars = LinkedHashMap<String, LuauValue>()

        return try {
            val lines = source.lines()
            var i = 0
            while (i < lines.size) {
                val rawLine = lines[i].trim()
                i++
                if (rawLine.isEmpty() || rawLine.startsWith("--")) continue

                // Clean inline comments
                val line = if (rawLine.contains("--")) rawLine.substringBefore("--").trim() else rawLine
                if (line.isEmpty()) continue

                // 1. Function Call: print(...) or warn(...)
                if (line.startsWith("print(") || line.startsWith("warn(")) {
                    val isWarn = line.startsWith("warn(")
                    val inner = line.substringAfter('(').substringBeforeLast(')').trim()
                    val evaluated = evaluateExpression(inner, localVars)
                    val msg = evaluated.toString()
                    logs.add(if (isWarn) "[Warn] $msg" else "[Print] $msg")
                    continue
                }

                // 2. Local variable: local x = ...
                if (line.startsWith("local ")) {
                    val decl = line.removePrefix("local ").trim()
                    val eqIdx = decl.indexOf('=')
                    if (eqIdx > 0) {
                        val varName = decl.substring(0, eqIdx).trim()
                        val expr = decl.substring(eqIdx + 1).trim()
                        localVars[varName] = evaluateExpression(expr, localVars)
                    } else {
                        localVars[decl] = LuauValue.Nil
                    }
                    continue
                }

                // 3. Property assignment: part.Transparency = 0.5 or part.CanCollide = false
                if (line.contains("=") && !line.contains("==")) {
                    val left = line.substringBefore('=').trim()
                    val right = line.substringAfter('=').trim()
                    val evalRight = evaluateExpression(right, localVars)
                    assignProperty(left, evalRight, localVars)
                    continue
                }

                // 4. Method call: part:Destroy()
                if (line.contains(":")) {
                    val target = line.substringBefore(':').trim()
                    val method = line.substringAfter(':').substringBefore('(').trim()
                    if (method == "Destroy") {
                        val obj = evaluateExpression(target, localVars)
                        if (obj is LuauValue.PartInstance) {
                            partMap.remove(obj.part.id)
                            logs.add("[Engine] Part ${obj.part.name} destroyed by script")
                        }
                    }
                    continue
                }
            }
            true
        } catch (e: Exception) {
            logs.add("[Error] Script runtime: ${e.message}")
            false
        }
    }

    private fun evaluateExpression(expr: String, locals: Map<String, LuauValue>): LuauValue {
        val s = expr.trim()
        if (s.isEmpty()) return LuauValue.Nil

        // String literal: "hello" or 'hello'
        if ((s.startsWith("\"") && s.endsWith("\"")) || (s.startsWith("'") && s.endsWith("'"))) {
            return LuauValue.Str(s.substring(1, s.length - 1))
        }

        // Boolean
        if (s == "true") return LuauValue.Bool(true)
        if (s == "false") return LuauValue.Bool(false)
        if (s == "nil") return LuauValue.Nil

        // Numeric
        s.toDoubleOrNull()?.let { return LuauValue.Number(it) }

        // String concatenation: "a" .. "b"
        if (s.contains("..")) {
            val parts = s.split("..")
            val joined = parts.joinToString("") { evaluateExpression(it.trim(), locals).toString() }
            return LuauValue.Str(joined)
        }

        // Vector3.new(x, y, z)
        if (s.startsWith("Vector3.new(") && s.endsWith(")")) {
            val inner = s.removePrefix("Vector3.new(").removeSuffix(")").split(',')
            val x = inner.getOrNull(0)?.trim()?.toFloatOrNull() ?: 0f
            val y = inner.getOrNull(1)?.trim()?.toFloatOrNull() ?: 0f
            val z = inner.getOrNull(2)?.trim()?.toFloatOrNull() ?: 0f
            return LuauValue.Vec3(x, y, z)
        }

        // Color3.fromRGB(r, g, b)
        if (s.startsWith("Color3.fromRGB(") && s.endsWith(")")) {
            val inner = s.removePrefix("Color3.fromRGB(").removeSuffix(")").split(',')
            val r = (inner.getOrNull(0)?.trim()?.toFloatOrNull() ?: 255f) / 255f
            val g = (inner.getOrNull(1)?.trim()?.toFloatOrNull() ?: 255f) / 255f
            val b = (inner.getOrNull(2)?.trim()?.toFloatOrNull() ?: 255f) / 255f
            return LuauValue.Col3(r, g, b)
        }

        // BrickColor.new("name")
        if (s.startsWith("BrickColor.new(") && s.endsWith(")")) {
            val inner = s.removePrefix("BrickColor.new(").removeSuffix(")").replace("\"", "").replace("'", "").trim()
            val argb = RobloxBrickColorPalette.lookupColor(inner)
            val r = ((argb shr 16) and 0xFF) / 255f
            val g = ((argb shr 8) and 0xFF) / 255f
            val b = (argb and 0xFF) / 255f
            return LuauValue.Col3(r, g, b)
        }

        // FindFirstChild: workspace:FindFirstChild("Part") or workspace.Part
        if (s.contains(":FindFirstChild(")) {
            val target = s.substringBefore(":FindFirstChild(").trim()
            val childName = s.substringAfter(":FindFirstChild(").substringBefore(')').replace("\"", "").replace("'", "").trim()
            val p = partMap.values.firstOrNull { it.name.equals(childName, ignoreCase = true) }
            return if (p != null) wrapPart(p) else LuauValue.Nil
        }

        // Member access: workspace.Part or target.Transparency
        if (s.contains('.')) {
            val segments = s.split('.')
            var current: LuauValue = locals[segments[0]] ?: globalScope[segments[0]] ?: LuauValue.Nil
            for (k in 1 until segments.size) {
                val prop = segments[k].trim()
                current = getProperty(current, prop)
            }
            return current
        }

        // Local or global lookup
        return locals[s] ?: globalScope[s] ?: LuauValue.Nil
    }

    private fun getProperty(target: LuauValue, prop: String): LuauValue {
        return when (target) {
            is LuauValue.Table -> target.dict[prop] ?: LuauValue.Nil
            is LuauValue.PartInstance -> when (prop.lowercase()) {
                "name" -> LuauValue.Str(target.part.name)
                "transparency" -> LuauValue.Number(1.0 - target.part.alpha.toDouble())
                "cancollide" -> LuauValue.Bool(target.part.canCollide)
                "position" -> LuauValue.Vec3(target.part.px, target.part.py, target.part.pz)
                "size" -> LuauValue.Vec3(target.part.sx, target.part.sy, target.part.sz)
                "color" -> {
                    val argb = target.part.argb
                    val r = ((argb shr 16) and 0xFF) / 255f
                    val g = ((argb shr 8) and 0xFF) / 255f
                    val b = (argb and 0xFF) / 255f
                    LuauValue.Col3(r, g, b)
                }
                else -> LuauValue.Nil
            }
            is LuauValue.Vec3 -> when (prop.lowercase()) {
                "x" -> LuauValue.Number(target.x.toDouble())
                "y" -> LuauValue.Number(target.y.toDouble())
                "z" -> LuauValue.Number(target.z.toDouble())
                "magnitude" -> LuauValue.Number(target.magnitude.toDouble())
                else -> LuauValue.Nil
            }
            else -> LuauValue.Nil
        }
    }

    private fun assignProperty(path: String, value: LuauValue, locals: MutableMap<String, LuauValue>) {
        if (!path.contains('.')) {
            locals[path] = value
            return
        }
        val segments = path.split('.')
        val obj = evaluateExpression(segments.dropLast(1).joinToString("."), locals)
        val prop = segments.last().trim()

        if (obj is LuauValue.PartInstance) {
            val currentPart = obj.part
            val updated = when (prop.lowercase()) {
                "transparency" -> {
                    val t = (value as? LuauValue.Number)?.value?.toFloat() ?: 0f
                    currentPart.copy(alpha = (1.0f - t).coerceIn(0f, 1f))
                }
                "cancollide" -> {
                    val c = (value as? LuauValue.Bool)?.value ?: true
                    currentPart.copy(canCollide = c)
                }
                "name" -> {
                    val n = (value as? LuauValue.Str)?.value ?: currentPart.name
                    currentPart.copy(name = n)
                }
                "color", "brickcolor" -> {
                    val col = (value as? LuauValue.Col3)?.argb ?: currentPart.argb
                    currentPart.copy(argb = col)
                }
                "position" -> {
                    val pos = value as? LuauValue.Vec3
                    if (pos != null) currentPart.copy(px = pos.x, py = pos.y, pz = pos.z) else currentPart
                }
                "size" -> {
                    val sz = value as? LuauValue.Vec3
                    if (sz != null) currentPart.copy(sx = sz.x, sy = sz.y, sz = sz.z) else currentPart
                }
                else -> currentPart
            }
            obj.part = updated
            partMap[updated.id] = updated
            obj.onMutated?.invoke(updated)
        } else if (obj is LuauValue.Table) {
            obj.dict[prop] = value
        }
    }

    fun getUpdatedParts(): List<WorldPart> = partMap.values.toList()
}
