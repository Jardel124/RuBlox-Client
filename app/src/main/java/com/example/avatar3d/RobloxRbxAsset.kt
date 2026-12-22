package com.example.avatar3d

import com.example.data.model.AvatarType
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Normalized representation of a Roblox `rbxassetid://{id}` reference.
 */
data class RbxAssetUri(
    val id: Long,
    val canonicalUri: String = "rbxassetid://$id",
) {
    val assetDeliveryV1Url: String
        get() = "https://assetdelivery.roblox.com/v1/asset/?id=$id"

    companion object {
        private val URI_ID_REGEX = Regex("""(?:rbxassetid://|roblox\.com/asset/\?id=|assetdelivery\.roblox\.com/v\d+/asset/\?id=)(\d{4,16})""", RegexOption.IGNORE_CASE)

        fun parse(raw: String?): RbxAssetUri? {
            if (raw.isNullOrBlank()) return null
            val trimmed = raw.trim()
            trimmed.toLongOrNull()?.takeIf { it > 0L }?.let { return RbxAssetUri(it) }
            val match = URI_ID_REGEX.find(trimmed) ?: return null
            val id = match.groupValues[1].toLongOrNull()?.takeIf { it > 0L } ?: return null
            return RbxAssetUri(id)
        }
    }
}

enum class RobloxEasingStyle(val tokenValue: Int) {
    LINEAR(0),
    CONSTANT(1),
    ELASTIC(2),
    CUBIC(3),
    BOUNCE(4),
    CUBIC_V2(5);

    companion object {
        fun fromToken(token: Int): RobloxEasingStyle = when (token) {
            1 -> CONSTANT
            2 -> ELASTIC
            3 -> CUBIC
            4 -> BOUNCE
            5 -> CUBIC_V2
            else -> LINEAR
        }
    }
}

enum class RobloxEasingDirection(val tokenValue: Int) {
    IN(0),
    OUT(1),
    IN_OUT(2);

    companion object {
        fun fromToken(token: Int): RobloxEasingDirection = when (token) {
            1 -> OUT
            2 -> IN_OUT
            else -> IN
        }
    }
}

object RobloxEasingEvaluator {
    fun evaluate(rawAlpha: Float, style: RobloxEasingStyle, direction: RobloxEasingDirection): Float {
        val t = rawAlpha.coerceIn(0f, 1f)
        if (style == RobloxEasingStyle.LINEAR) return t
        if (style == RobloxEasingStyle.CONSTANT) return if (t >= 1f) 1f else 0f

        fun easeIn(x: Float): Float = when (style) {
            RobloxEasingStyle.CUBIC, RobloxEasingStyle.CUBIC_V2 -> x * x * x
            RobloxEasingStyle.ELASTIC -> {
                if (x <= 0f || x >= 1f) x
                else -2f.pow(10f * x - 10f) * sin((x * 10f - 10.75f) * (2f * PI.toFloat() / 3f))
            }
            RobloxEasingStyle.BOUNCE -> 1f - bounceOut(1f - x)
            else -> x
        }

        fun easeOut(x: Float): Float = when (style) {
            RobloxEasingStyle.CUBIC, RobloxEasingStyle.CUBIC_V2 -> 1f - (1f - x).let { it * it * it }
            RobloxEasingStyle.ELASTIC -> {
                if (x <= 0f || x >= 1f) x
                else 2f.pow(-10f * x) * sin((x * 10f - 0.75f) * (2f * PI.toFloat() / 3f)) + 1f
            }
            RobloxEasingStyle.BOUNCE -> bounceOut(x)
            else -> x
        }

        return when (direction) {
            RobloxEasingDirection.IN -> easeIn(t)
            RobloxEasingDirection.OUT -> easeOut(t)
            RobloxEasingDirection.IN_OUT -> if (t < 0.5f) 0.5f * easeIn(t * 2f) else 0.5f + 0.5f * easeOut((t - 0.5f) * 2f)
        }.coerceIn(0f, 1f)
    }

    private fun bounceOut(x: Float): Float {
        val n1 = 7.5625f
        val d1 = 2.75f
        return when {
            x < 1f / d1 -> n1 * x * x
            x < 2f / d1 -> {
                val t = x - 1.5f / d1
                n1 * t * t + 0.75f
            }
            x < 2.5f / d1 -> {
                val t = x - 2.25f / d1
                n1 * t * t + 0.9375f
            }
            else -> {
                val t = x - 2.625f / d1
                n1 * t * t + 0.984375f
            }
        }
    }
}

/**
 * Joint Pose extracted from a Roblox `Pose` XML node or authored clip.
 * Supports full CFrame quaternion rotation (`quat`) and local translation (`tx, ty, tz`).
 */
data class RbxJointPose(
    val jointName: String,
    val quat: Quat = Quat.IDENTITY,
    val tx: Float = 0f,
    val ty: Float = 0f,
    val tz: Float = 0f,
    val weight: Float = 1f,
    val easingStyle: RobloxEasingStyle = RobloxEasingStyle.CUBIC,
    val easingDirection: RobloxEasingDirection = RobloxEasingDirection.IN_OUT,
) {
    fun interpolateTo(target: RbxJointPose, rawAlpha: Float): RbxJointPose {
        val eased = RobloxEasingEvaluator.evaluate(rawAlpha, easingStyle, easingDirection)
        return RbxJointPose(
            jointName = jointName,
            quat = quat.slerp(target.quat, eased),
            tx = tx + (target.tx - tx) * eased,
            ty = ty + (target.ty - ty) * eased,
            tz = tz + (target.tz - tz) * eased,
            weight = weight + (target.weight - weight) * eased,
            easingStyle = target.easingStyle,
            easingDirection = target.easingDirection,
        )
    }

    fun toMatrix(): FloatArray = Mat4.fromTranslationQuat(tx, ty, tz, quat)

    /**
     * Converts a raw Roblox Studio Pose (`-Z` forward) into our rig's `+Z` forward space
     * by applying an exact 180° rotation around the Y-axis:
     * q' = (-x, y, -z, w), tx' = -tx, ty' = ty, tz' = -tz.
     */
    fun robloxFrontToRigFront(): RbxJointPose = copy(
        quat = Quat(-quat.x, quat.y, -quat.z, quat.w).normalized(),
        tx = -tx,
        tz = -tz,
    )

    companion object {
        fun fromEuler(
            jointName: String,
            rx: Float = 0f,
            ry: Float = 0f,
            rz: Float = 0f,
            tx: Float = 0f,
            ty: Float = 0f,
            tz: Float = 0f,
            weight: Float = 1f,
        ): RbxJointPose = RbxJointPose(
            jointName = jointName,
            quat = Quat.fromEuler(rx, ry, rz),
            tx = tx,
            ty = ty,
            tz = tz,
            weight = weight,
        )
    }
}

data class RbxKeyframe(
    val time: Float,
    val poses: Map<String, RbxJointPose>,
    val rootOffsetY: Float = 0f,
    val rootPitch: Float = 0f,
)

data class RbxKeyframeSequence(
    val name: String,
    val rbxAssetId: String?,
    val rigType: AvatarType,
    val priority: AnimationPriority,
    val looped: Boolean,
    val duration: Float,
    val keyframes: List<RbxKeyframe>,
) {
    fun sample(timeSeconds: Float): Triple<Map<String, RbxJointPose>, Float, Float> {
        if (keyframes.isEmpty()) return Triple(emptyMap(), 0f, 0f)
        val sorted = keyframes
        val effectiveDuration = duration.coerceAtLeast(sorted.last().time).coerceAtLeast(0.01f)
        val t = if (looped) {
            val m = timeSeconds % effectiveDuration
            if (m < 0f) m + effectiveDuration else m
        } else {
            timeSeconds.coerceIn(0f, effectiveDuration)
        }

        if (sorted.size == 1) {
            val k = sorted[0]
            return Triple(k.poses, k.rootOffsetY, k.rootPitch)
        }

        var k0 = sorted.first()
        var k1 = sorted.last()
        if (t <= k0.time) {
            k1 = k0
        } else if (t >= k1.time) {
            k0 = k1
        } else {
            for (i in 0 until sorted.size - 1) {
                val a = sorted[i]
                val b = sorted[i + 1]
                if (t >= a.time && t <= b.time) {
                    k0 = a
                    k1 = b
                    break
                }
            }
        }

        val span = (k1.time - k0.time).coerceAtLeast(1e-4f)
        val rawAlpha = if (k0 === k1) 0f else ((t - k0.time) / span).coerceIn(0f, 1f)

        val allJoints = HashSet<String>(k0.poses.size + k1.poses.size)
        allJoints.addAll(k0.poses.keys)
        allJoints.addAll(k1.poses.keys)

        val out = HashMap<String, RbxJointPose>(allJoints.size)
        for (joint in allJoints) {
            val p0 = k0.poses[joint] ?: RbxJointPose(jointName = joint, weight = 0f)
            val p1 = k1.poses[joint] ?: RbxJointPose(jointName = joint, weight = 0f)
            val interpolated = p0.interpolateTo(p1, rawAlpha)
            if (interpolated.weight > 0.001f) {
                out[joint] = interpolated
            }
        }
        val smoothAlpha = rawAlpha * rawAlpha * (3f - 2f * rawAlpha)
        val rootY = k0.rootOffsetY + (k1.rootOffsetY - k0.rootOffsetY) * smoothAlpha
        val rootPitch = k0.rootPitch + (k1.rootPitch - k0.rootPitch) * smoothAlpha
        return Triple(out, rootY, rootPitch)
    }
}

/**
 * Stateful playback track mimicking Roblox `AnimationTrack` under an `Animator`.
 */
class RobloxAnimationTrack(
    val sequence: RbxKeyframeSequence,
    var speed: Float = 1.0f,
    var targetWeight: Float = 1.0f,
) {
    var timePosition: Float = 0f
    var isPlaying: Boolean = false
        private set
    private var currentWeight: Float = 0f
    private var fadeRate: Float = 5f
    private var stopping: Boolean = false

    val priority: AnimationPriority get() = sequence.priority
    val looped: Boolean get() = sequence.looped
    val length: Float get() = sequence.duration
    val currentBlendWeight: Float get() = currentWeight

    fun play(fadeTimeSeconds: Float = 0.18f, weight: Float = 1.0f, playbackSpeed: Float = 1.0f) {
        speed = playbackSpeed
        targetWeight = weight.coerceIn(0f, 1f)
        fadeRate = 1f / fadeTimeSeconds.coerceAtLeast(0.02f)
        stopping = false
        isPlaying = true
        if (!looped && timePosition >= length) {
            timePosition = 0f
        }
    }

    fun stop(fadeTimeSeconds: Float = 0.18f) {
        fadeRate = 1f / fadeTimeSeconds.coerceAtLeast(0.02f)
        stopping = true
    }

    fun step(dtSeconds: Float): Triple<Map<String, RbxJointPose>, Float, Float> {
        if (!isPlaying && currentWeight <= 0.001f) {
            return Triple(emptyMap(), 0f, 0f)
        }
        timePosition += dtSeconds * speed
        if (!looped && timePosition >= length && length > 0f) {
            timePosition = length
            stopping = true
        }
        if (stopping) {
            currentWeight = (currentWeight - fadeRate * dtSeconds).coerceAtLeast(0f)
            if (currentWeight <= 0.001f) {
                isPlaying = false
                stopping = false
            }
        } else {
            currentWeight = if (currentWeight < targetWeight) {
                (currentWeight + fadeRate * dtSeconds).coerceAtMost(targetWeight)
            } else {
                (currentWeight - fadeRate * dtSeconds).coerceAtLeast(targetWeight)
            }
        }
        return sequence.sample(timePosition)
    }
}

/**
 * XXE-safe parser for Roblox XML `KeyframeSequence` and `Animation` assets fetched via `rbxassetid://`.
 */
object KeyframeSequenceParser {

    /**
     * Maps Roblox child `Pose.Name` (body part name) onto our `Motor6D` joint name
     * for both R6 and R15 rigs.
     */
    fun mapPosePartNameToJoint(posePartName: String, rigType: AvatarType): String? {
        val clean = posePartName.trim()
        if (clean.equals("HumanoidRootPart", ignoreCase = true)) {
            return if (rigType == AvatarType.R6) "RootJoint" else "Root"
        }
        if (rigType == AvatarType.R6) {
            return when (clean) {
                "Torso", "RootJoint" -> "RootJoint"
                "Head", "Neck" -> "Neck"
                "Left Arm", "Left Shoulder" -> "Left Shoulder"
                "Right Arm", "Right Shoulder" -> "Right Shoulder"
                "Left Leg", "Left Hip" -> "Left Hip"
                "Right Leg", "Right Hip" -> "Right Hip"
                // Allow R15 clip partial fallback onto R6
                "UpperTorso", "LowerTorso" -> "RootJoint"
                "LeftUpperArm" -> "Left Shoulder"
                "RightUpperArm" -> "Right Shoulder"
                "LeftUpperLeg" -> "Left Hip"
                "RightUpperLeg" -> "Right Hip"
                else -> null
            }
        }
        return when (clean) {
            "LowerTorso", "Root" -> "Root"
            "UpperTorso", "Waist" -> "Waist"
            "Head", "Neck" -> "Neck"
            "LeftUpperArm", "LeftShoulder" -> "LeftShoulder"
            "LeftLowerArm", "LeftElbow" -> "LeftElbow"
            "LeftHand", "LeftWrist" -> "LeftWrist"
            "RightUpperArm", "RightShoulder" -> "RightShoulder"
            "RightLowerArm", "RightElbow" -> "RightElbow"
            "RightHand", "RightWrist" -> "RightWrist"
            "LeftUpperLeg", "LeftHip" -> "LeftHip"
            "LeftLowerLeg", "LeftKnee" -> "LeftKnee"
            "LeftFoot", "LeftAnkle" -> "LeftAnkle"
            "RightUpperLeg", "RightHip" -> "RightHip"
            "RightLowerLeg", "RightKnee" -> "RightKnee"
            "RightFoot", "RightAnkle" -> "RightAnkle"
            // Allow R6 clip fallback onto R15
            "Torso" -> "Waist"
            "Left Arm" -> "LeftShoulder"
            "Right Arm" -> "RightShoulder"
            "Left Leg" -> "LeftHip"
            "Right Leg" -> "RightHip"
            else -> null
        }
    }

    /**
     * If XML is an `<Item class="Animation">` wrapper pointing to `<Content name="AnimationId">`,
     * returns the referenced target `RbxAssetUri`.
     */
    fun extractTargetAnimationIdFromXml(xml: String): RbxAssetUri? {
        val contentRegex = Regex(
            """<Content\s+name="AnimationId"[^>]*>\s*(?:<url>([^<]+)</url>|([^<]+))""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        )
        val raw = contentRegex.find(xml)?.let { it.groupValues[1].ifBlank { it.groupValues[2] } }
        return RbxAssetUri.parse(raw)
    }

    fun extractTargetAnimationIdFromBytes(bytes: ByteArray): RbxAssetUri? = when {
        RobloxAssetXmlParser.isRobloxXml(bytes) -> extractTargetAnimationIdFromXml(String(bytes, Charsets.UTF_8))
        RobloxRbxmBinaryParser.isBinaryRbxm(bytes) -> RobloxRbxmBinaryParser.extractTargetAnimationId(bytes)
        else -> null
    }

    fun parseBytes(
        bytes: ByteArray,
        rbxAssetId: String? = null,
        rigTypeHint: AvatarType? = null,
    ): RbxKeyframeSequence? = when {
        RobloxAssetXmlParser.isRobloxXml(bytes) -> parseKeyframeSequenceXml(String(bytes, Charsets.UTF_8), rbxAssetId, rigTypeHint)
        RobloxRbxmBinaryParser.isBinaryRbxm(bytes) -> RobloxRbxmBinaryParser.parseKeyframeSequence(bytes, rbxAssetId, rigTypeHint)
        else -> null
    }

    fun parseKeyframeSequenceXml(
        xml: String,
        rbxAssetId: String? = null,
        rigTypeHint: AvatarType? = null,
    ): RbxKeyframeSequence? {
        if (!xml.contains("KeyframeSequence", ignoreCase = true)) return null
        return try {
            val factory = DocumentBuilderFactory.newInstance().apply {
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
                runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
                isExpandEntityReferences = false
            }
            val doc = factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
            val seqElem = findFirstItemByClass(doc.documentElement, "KeyframeSequence") ?: return null
            val props = getPropertiesElement(seqElem)
            val seqName = getPropertyText(props, "Name")?.takeIf { it.isNotBlank() } ?: "KeyframeSequence"
            val looped = getPropertyText(props, "Loop")?.equals("true", ignoreCase = true) ?: true
            val priorityToken = getPropertyText(props, "Priority")?.toIntOrNull() ?: 2
            val priority = when (priorityToken) {
                0 -> AnimationPriority.CORE
                1 -> AnimationPriority.IDLE
                2 -> AnimationPriority.MOVEMENT
                else -> AnimationPriority.ACTION
            }

            val keyframeElems = childItemsByClass(seqElem, "Keyframe")
            if (keyframeElems.isEmpty()) return null

            // Auto-detect R6 vs R15 if hint wasn't forced
            val detectedRig = rigTypeHint ?: detectRigTypeFromKeyframes(keyframeElems)

            val parsedKeyframes = keyframeElems.mapNotNull { kfElem ->
                val kfProps = getPropertiesElement(kfElem)
                val time = getPropertyText(kfProps, "Time")?.toFloatOrNull() ?: return@mapNotNull null
                val poseMap = linkedMapOf<String, RbxJointPose>()
                var rootOffsetY = 0f

                fun walkPoses(parent: Element) {
                    for (poseElem in childItemsByClass(parent, "Pose")) {
                        val pProps = getPropertiesElement(poseElem)
                        val poseName = getPropertyText(pProps, "Name").orEmpty()
                        val weight = (getPropertyText(pProps, "Weight")?.toFloatOrNull() ?: 1f).coerceIn(0f, 1f)
                        val styleToken = getPropertyText(pProps, "EasingStyle")?.toIntOrNull() ?: 0
                        val dirToken = getPropertyText(pProps, "EasingDirection")?.toIntOrNull() ?: 0
                        val cf = parseCFrame(pProps)

                        if (poseName.equals("HumanoidRootPart", ignoreCase = true) || poseName.equals("LowerTorso", ignoreCase = true) || poseName.equals("Torso", ignoreCase = true)) {
                            rootOffsetY = cf.ty
                        }
                        val jointName = mapPosePartNameToJoint(poseName, detectedRig)
                        if (jointName != null && weight > 0.001f) {
                            poseMap[jointName] = RbxJointPose(
                                jointName = jointName,
                                quat = cf.quat,
                                tx = cf.tx,
                                ty = cf.ty,
                                tz = cf.tz,
                                weight = weight,
                                easingStyle = RobloxEasingStyle.fromToken(styleToken),
                                easingDirection = RobloxEasingDirection.fromToken(dirToken),
                            ).robloxFrontToRigFront()
                        }
                        walkPoses(poseElem)
                    }
                }
                walkPoses(kfElem)

                RbxKeyframe(
                    time = time.coerceAtLeast(0f),
                    poses = poseMap,
                    rootOffsetY = rootOffsetY,
                )
            }.sortedBy { it.time }

            if (parsedKeyframes.isEmpty()) return null
            val duration = parsedKeyframes.last().time.coerceAtLeast(0.1f)
            RbxKeyframeSequence(
                name = seqName,
                rbxAssetId = rbxAssetId,
                rigType = detectedRig,
                priority = priority,
                looped = looped,
                duration = duration,
                keyframes = parsedKeyframes,
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun detectRigTypeFromKeyframes(kfElems: List<Element>): AvatarType {
        val rawNames = mutableListOf<String>()
        fun collect(parent: Element) {
            for (pose in childItemsByClass(parent, "Pose")) {
                getPropertyText(getPropertiesElement(pose), "Name")?.let { rawNames.add(it) }
                collect(pose)
            }
        }
        kfElems.take(2).forEach { collect(it) }
        return if (rawNames.any { it.contains("UpperTorso", true) || it.contains("LeftUpperArm", true) }) {
            AvatarType.R15
        } else {
            AvatarType.R6
        }
    }

    private fun findFirstItemByClass(root: Element, className: String): Element? {
        if (root.tagName == "Item" && root.getAttribute("class").equals(className, ignoreCase = true)) {
            return root
        }
        val children = root.childNodes
        for (i in 0 until children.length) {
            val n = children.item(i)
            if (n.nodeType == Node.ELEMENT_NODE) {
                val found = findFirstItemByClass(n as Element, className)
                if (found != null) return found
            }
        }
        return null
    }

    private fun childItemsByClass(parent: Element, className: String): List<Element> {
        val out = mutableListOf<Element>()
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val n = children.item(i)
            if (n.nodeType == Node.ELEMENT_NODE) {
                val el = n as Element
                if (el.tagName == "Item" && el.getAttribute("class").equals(className, ignoreCase = true)) {
                    out.add(el)
                }
            }
        }
        return out
    }

    private fun getPropertiesElement(itemElem: Element): Element? {
        val children = itemElem.childNodes
        for (i in 0 until children.length) {
            val n = children.item(i)
            if (n.nodeType == Node.ELEMENT_NODE && (n as Element).tagName == "Properties") {
                return n
            }
        }
        return null
    }

    private fun getPropertyText(props: Element?, propName: String): String? {
        if (props == null) return null
        val children = props.childNodes
        for (i in 0 until children.length) {
            val n = children.item(i)
            if (n.nodeType == Node.ELEMENT_NODE) {
                val el = n as Element
                if (el.getAttribute("name").equals(propName, ignoreCase = true)) {
                    return el.textContent?.trim()
                }
            }
        }
        return null
    }

    private data class ParsedCFrame(val tx: Float, val ty: Float, val tz: Float, val quat: Quat)

    private fun parseCFrame(props: Element?): ParsedCFrame {
        if (props == null) return ParsedCFrame(0f, 0f, 0f, Quat.IDENTITY)
        val children = props.childNodes
        for (i in 0 until children.length) {
            val n = children.item(i)
            if (n.nodeType == Node.ELEMENT_NODE) {
                val el = n as Element
                if (el.tagName == "CoordinateFrame" && el.getAttribute("name").equals("CFrame", ignoreCase = true)) {
                    fun f(tag: String, def: Float): Float {
                        val list = el.getElementsByTagName(tag)
                        if (list.length == 0) return def
                        return list.item(0).textContent?.trim()?.toFloatOrNull()?.takeIf { it.isFinite() } ?: def
                    }
                    val quat = Quat.fromRotationMatrix(
                        f("R00", 1f), f("R01", 0f), f("R02", 0f),
                        f("R10", 0f), f("R11", 1f), f("R12", 0f),
                        f("R20", 0f), f("R21", 0f), f("R22", 1f),
                    )
                    return ParsedCFrame(f("X", 0f), f("Y", 0f), f("Z", 0f), quat)
                }
            }
        }
        return ParsedCFrame(0f, 0f, 0f, Quat.IDENTITY)
    }
}

data class OfficialAnimPreset(
    val rbxAssetId: String,
    val label: String,
    val priority: AnimationPriority,
    val looped: Boolean,
)

/**
 * Official Roblox R15 & R6 `rbxassetid://` catalog IDs mapped cleanly onto native `RbxKeyframeSequence` clips.
 */
object RobloxOfficialAnimations {

    // Official Roblox R15 default Animate script IDs
    const val R15_IDLE_ID = "rbxassetid://507766388"
    const val R15_WALK_ID = "rbxassetid://507777826"
    const val R15_RUN_ID = "rbxassetid://507767714"
    const val R15_JUMP_ID = "rbxassetid://507765000"
    const val R15_FALL_ID = "rbxassetid://507767968"
    const val R15_WAVE_ID = "rbxassetid://507770239"
    const val R15_DANCE_ID = "rbxassetid://507771019"
    const val R15_CHEER_ID = "rbxassetid://507776043"
    const val R15_POINT_ID = "rbxassetid://507770453"
    const val R15_LAUGH_ID = "rbxassetid://507770818"

    // Official Roblox R6 default Animate script IDs
    const val R6_IDLE_ID = "rbxassetid://180435571"
    const val R6_WALK_ID = "rbxassetid://180426354"
    const val R6_JUMP_ID = "rbxassetid://125750702"
    const val R6_FALL_ID = "rbxassetid://180436148"
    const val R6_WAVE_ID = "rbxassetid://128777973"
    const val R6_DANCE_ID = "rbxassetid://182435998"
    const val R6_CHEER_ID = "rbxassetid://129423030"
    const val R6_POINT_ID = "rbxassetid://128853357"
    const val R6_LAUGH_ID = "rbxassetid://129423131"

    fun officialIdForState(rigType: AvatarType, state: AnimationState): String =
        if (rigType == AvatarType.R6) {
            when (state) {
                AnimationState.IDLE -> R6_IDLE_ID
                AnimationState.WALK, AnimationState.RUN -> R6_WALK_ID
                AnimationState.JUMP -> R6_JUMP_ID
                AnimationState.FALL -> R6_FALL_ID
            }
        } else {
            when (state) {
                AnimationState.IDLE -> R15_IDLE_ID
                AnimationState.WALK -> R15_WALK_ID
                AnimationState.RUN -> R15_RUN_ID
                AnimationState.JUMP -> R15_JUMP_ID
                AnimationState.FALL -> R15_FALL_ID
            }
        }

    fun presetsForRig(rigType: AvatarType): List<OfficialAnimPreset> =
        if (rigType == AvatarType.R6) {
            listOf(
                OfficialAnimPreset(R6_WAVE_ID, "Acenar", AnimationPriority.ACTION, false),
                OfficialAnimPreset(R6_DANCE_ID, "Dançar", AnimationPriority.ACTION, true),
                OfficialAnimPreset(R6_CHEER_ID, "Torcer", AnimationPriority.ACTION, false),
                OfficialAnimPreset(R6_POINT_ID, "Apontar", AnimationPriority.ACTION, false),
                OfficialAnimPreset(R6_LAUGH_ID, "Rir", AnimationPriority.ACTION, false),
            )
        } else {
            listOf(
                OfficialAnimPreset(R15_WAVE_ID, "Acenar", AnimationPriority.ACTION, false),
                OfficialAnimPreset(R15_DANCE_ID, "Dançar", AnimationPriority.ACTION, true),
                OfficialAnimPreset(R15_CHEER_ID, "Torcer", AnimationPriority.ACTION, false),
                OfficialAnimPreset(R15_POINT_ID, "Apontar", AnimationPriority.ACTION, false),
                OfficialAnimPreset(R15_LAUGH_ID, "Rir", AnimationPriority.ACTION, false),
            )
        }

    fun resolveBuiltInByUri(uriOrId: String, rigType: AvatarType): RbxKeyframeSequence? {
        val parsed = RbxAssetUri.parse(uriOrId) ?: return null
        return when (parsed.canonicalUri) {
            R15_IDLE_ID -> fromAnimationClip(RobloxAnimationLibrary.clipFor(AvatarType.R15, AnimationState.IDLE), R15_IDLE_ID)
            R15_WALK_ID -> fromAnimationClip(RobloxAnimationLibrary.clipFor(AvatarType.R15, AnimationState.WALK), R15_WALK_ID)
            R15_RUN_ID -> fromAnimationClip(RobloxAnimationLibrary.clipFor(AvatarType.R15, AnimationState.RUN), R15_RUN_ID)
            R15_JUMP_ID -> fromAnimationClip(RobloxAnimationLibrary.clipFor(AvatarType.R15, AnimationState.JUMP), R15_JUMP_ID)
            R15_FALL_ID -> fromAnimationClip(RobloxAnimationLibrary.clipFor(AvatarType.R15, AnimationState.FALL), R15_FALL_ID)
            R6_IDLE_ID -> fromAnimationClip(RobloxAnimationLibrary.clipFor(AvatarType.R6, AnimationState.IDLE), R6_IDLE_ID)
            R6_WALK_ID -> fromAnimationClip(RobloxAnimationLibrary.clipFor(AvatarType.R6, AnimationState.WALK), R6_WALK_ID)
            R6_JUMP_ID -> fromAnimationClip(RobloxAnimationLibrary.clipFor(AvatarType.R6, AnimationState.JUMP), R6_JUMP_ID)
            R6_FALL_ID -> fromAnimationClip(RobloxAnimationLibrary.clipFor(AvatarType.R6, AnimationState.FALL), R6_FALL_ID)
            R15_WAVE_ID, R6_WAVE_ID -> waveSequence(rigType, parsed.canonicalUri)
            R15_DANCE_ID, R6_DANCE_ID -> danceSequence(rigType, parsed.canonicalUri)
            R15_CHEER_ID, R6_CHEER_ID -> cheerSequence(rigType, parsed.canonicalUri)
            R15_POINT_ID, R6_POINT_ID -> pointSequence(rigType, parsed.canonicalUri)
            R15_LAUGH_ID, R6_LAUGH_ID -> laughSequence(rigType, parsed.canonicalUri)
            else -> null
        }
    }

    fun fromAnimationClip(clip: AnimationClip, rbxId: String? = null): RbxKeyframeSequence {
        val resolvedId = rbxId ?: officialIdForState(clip.rigType, clip.state)
        return RbxKeyframeSequence(
            name = clip.name,
            rbxAssetId = resolvedId,
            rigType = clip.rigType,
            priority = clip.priority,
            looped = clip.looped,
            duration = clip.duration,
            keyframes = clip.keyframes.map { kf ->
                RbxKeyframe(
                    time = kf.time,
                    rootOffsetY = kf.rootOffsetY,
                    rootPitch = kf.rootPitch,
                    poses = kf.poses.mapValues { (joint, p) ->
                        RbxJointPose.fromEuler(
                            jointName = joint,
                            rx = p.rx,
                            ry = p.ry,
                            rz = p.rz,
                            tx = p.tx,
                            ty = p.ty,
                            tz = p.tz,
                        )
                    },
                )
            },
        )
    }

    private fun deg(d: Float): Float = (d * PI / 180.0).toFloat()

    private fun waveSequence(rigType: AvatarType, uri: String): RbxKeyframeSequence {
        if (rigType == AvatarType.R6) {
            return RbxKeyframeSequence(
                name = "R6_Wave",
                rbxAssetId = uri,
                rigType = AvatarType.R6,
                priority = AnimationPriority.ACTION,
                looped = false,
                duration = 1.65f,
                keyframes = listOf(
                    RbxKeyframe(0.0f, mapOf("Right Shoulder" to RbxJointPose.fromEuler("Right Shoulder", rx = deg(15f), rz = deg(8f)))),
                    RbxKeyframe(0.32f, mapOf(
                        "Neck" to RbxJointPose.fromEuler("Neck", ry = deg(8f), rz = deg(-6f)),
                        "Right Shoulder" to RbxJointPose.fromEuler("Right Shoulder", rx = deg(148f), rz = deg(22f)),
                    )),
                    RbxKeyframe(0.62f, mapOf(
                        "Neck" to RbxJointPose.fromEuler("Neck", ry = deg(8f), rz = deg(-8f)),
                        "Right Shoulder" to RbxJointPose.fromEuler("Right Shoulder", rx = deg(146f), rz = deg(-14f)),
                    )),
                    RbxKeyframe(0.95f, mapOf(
                        "Neck" to RbxJointPose.fromEuler("Neck", ry = deg(8f), rz = deg(-5f)),
                        "Right Shoulder" to RbxJointPose.fromEuler("Right Shoulder", rx = deg(148f), rz = deg(22f)),
                    )),
                    RbxKeyframe(1.28f, mapOf(
                        "Neck" to RbxJointPose.fromEuler("Neck", ry = deg(6f)),
                        "Right Shoulder" to RbxJointPose.fromEuler("Right Shoulder", rx = deg(146f), rz = deg(-12f)),
                    )),
                    RbxKeyframe(1.65f, mapOf("Right Shoulder" to RbxJointPose.fromEuler("Right Shoulder", rx = deg(0f), rz = deg(4f)))),
                ),
            )
        }
        return RbxKeyframeSequence(
            name = "R15_Wave",
            rbxAssetId = uri,
            rigType = AvatarType.R15,
            priority = AnimationPriority.ACTION,
            looped = false,
            duration = 1.70f,
            keyframes = listOf(
                RbxKeyframe(0.0f, mapOf(
                    "RightShoulder" to RbxJointPose.fromEuler("RightShoulder", rx = deg(18f), rz = deg(10f)),
                    "RightElbow" to RbxJointPose.fromEuler("RightElbow", rx = deg(20f)),
                )),
                RbxKeyframe(0.32f, mapOf(
                    "Neck" to RbxJointPose.fromEuler("Neck", ry = deg(-10f), rz = deg(6f)),
                    "RightShoulder" to RbxJointPose.fromEuler("RightShoulder", rx = deg(138f), rz = deg(28f)),
                    "RightElbow" to RbxJointPose.fromEuler("RightElbow", rx = deg(38f), rz = deg(-18f)),
                    "RightWrist" to RbxJointPose.fromEuler("RightWrist", rz = deg(-14f)),
                )),
                RbxKeyframe(0.64f, mapOf(
                    "Neck" to RbxJointPose.fromEuler("Neck", ry = deg(-10f), rz = deg(8f)),
                    "RightShoulder" to RbxJointPose.fromEuler("RightShoulder", rx = deg(138f), rz = deg(8f)),
                    "RightElbow" to RbxJointPose.fromEuler("RightElbow", rx = deg(48f), rz = deg(18f)),
                    "RightWrist" to RbxJointPose.fromEuler("RightWrist", rz = deg(16f)),
                )),
                RbxKeyframe(0.98f, mapOf(
                    "Neck" to RbxJointPose.fromEuler("Neck", ry = deg(-8f), rz = deg(5f)),
                    "RightShoulder" to RbxJointPose.fromEuler("RightShoulder", rx = deg(138f), rz = deg(28f)),
                    "RightElbow" to RbxJointPose.fromEuler("RightElbow", rx = deg(38f), rz = deg(-18f)),
                    "RightWrist" to RbxJointPose.fromEuler("RightWrist", rz = deg(-14f)),
                )),
                RbxKeyframe(1.32f, mapOf(
                    "Neck" to RbxJointPose.fromEuler("Neck", ry = deg(-6f)),
                    "RightShoulder" to RbxJointPose.fromEuler("RightShoulder", rx = deg(135f), rz = deg(10f)),
                    "RightElbow" to RbxJointPose.fromEuler("RightElbow", rx = deg(44f), rz = deg(14f)),
                )),
                RbxKeyframe(1.70f, mapOf(
                    "RightShoulder" to RbxJointPose.fromEuler("RightShoulder", rx = deg(0f), rz = deg(6f)),
                    "RightElbow" to RbxJointPose.fromEuler("RightElbow", rx = deg(10f)),
                )),
            ),
        )
    }

    private fun danceSequence(rigType: AvatarType, uri: String): RbxKeyframeSequence {
        if (rigType == AvatarType.R6) {
            return RbxKeyframeSequence(
                name = "R6_Dance",
                rbxAssetId = uri,
                rigType = AvatarType.R6,
                priority = AnimationPriority.ACTION,
                looped = true,
                duration = 1.6f,
                keyframes = listOf(
                    RbxKeyframe(0.0f, mapOf(
                        "RootJoint" to RbxJointPose.fromEuler("RootJoint", ry = deg(-12f), rz = deg(-6f)),
                        "Left Shoulder" to RbxJointPose.fromEuler("Left Shoulder", rx = deg(75f), rz = deg(-32f)),
                        "Right Shoulder" to RbxJointPose.fromEuler("Right Shoulder", rx = deg(24f), rz = deg(18f)),
                        "Left Hip" to RbxJointPose.fromEuler("Left Hip", rx = deg(-22f), rz = deg(-8f)),
                        "Right Hip" to RbxJointPose.fromEuler("Right Hip", rx = deg(16f)),
                    ), rootOffsetY = 0.08f),
                    RbxKeyframe(0.4f, mapOf(
                        "RootJoint" to RbxJointPose.fromEuler("RootJoint", ry = deg(0f), rz = deg(0f)),
                        "Left Shoulder" to RbxJointPose.fromEuler("Left Shoulder", rx = deg(35f), rz = deg(-15f)),
                        "Right Shoulder" to RbxJointPose.fromEuler("Right Shoulder", rx = deg(35f), rz = deg(15f)),
                        "Left Hip" to RbxJointPose.fromEuler("Left Hip", rx = deg(0f)),
                        "Right Hip" to RbxJointPose.fromEuler("Right Hip", rx = deg(0f)),
                    ), rootOffsetY = -0.06f),
                    RbxKeyframe(0.8f, mapOf(
                        "RootJoint" to RbxJointPose.fromEuler("RootJoint", ry = deg(12f), rz = deg(6f)),
                        "Left Shoulder" to RbxJointPose.fromEuler("Left Shoulder", rx = deg(24f), rz = deg(-18f)),
                        "Right Shoulder" to RbxJointPose.fromEuler("Right Shoulder", rx = deg(75f), rz = deg(32f)),
                        "Left Hip" to RbxJointPose.fromEuler("Left Hip", rx = deg(16f)),
                        "Right Hip" to RbxJointPose.fromEuler("Right Hip", rx = deg(-22f), rz = deg(8f)),
                    ), rootOffsetY = 0.08f),
                    RbxKeyframe(1.2f, mapOf(
                        "RootJoint" to RbxJointPose.fromEuler("RootJoint", ry = deg(0f), rz = deg(0f)),
                        "Left Shoulder" to RbxJointPose.fromEuler("Left Shoulder", rx = deg(35f), rz = deg(-15f)),
                        "Right Shoulder" to RbxJointPose.fromEuler("Right Shoulder", rx = deg(35f), rz = deg(15f)),
                        "Left Hip" to RbxJointPose.fromEuler("Left Hip", rx = deg(0f)),
                        "Right Hip" to RbxJointPose.fromEuler("Right Hip", rx = deg(0f)),
                    ), rootOffsetY = -0.06f),
                    RbxKeyframe(1.6f, mapOf(
                        "RootJoint" to RbxJointPose.fromEuler("RootJoint", ry = deg(-12f), rz = deg(-6f)),
                        "Left Shoulder" to RbxJointPose.fromEuler("Left Shoulder", rx = deg(75f), rz = deg(-32f)),
                        "Right Shoulder" to RbxJointPose.fromEuler("Right Shoulder", rx = deg(24f), rz = deg(18f)),
                        "Left Hip" to RbxJointPose.fromEuler("Left Hip", rx = deg(-22f), rz = deg(-8f)),
                        "Right Hip" to RbxJointPose.fromEuler("Right Hip", rx = deg(16f)),
                    ), rootOffsetY = 0.08f),
                ),
            )
        }
        return RbxKeyframeSequence(
            name = "R15_Dance",
            rbxAssetId = uri,
            rigType = AvatarType.R15,
            priority = AnimationPriority.ACTION,
            looped = true,
            duration = 1.6f,
            keyframes = listOf(
                RbxKeyframe(0.0f, mapOf(
                    "Waist" to RbxJointPose.fromEuler("Waist", ry = deg(-16f), rz = deg(-8f)),
                    "Neck" to RbxJointPose.fromEuler("Neck", ry = deg(12f)),
                    "LeftShoulder" to RbxJointPose.fromEuler("LeftShoulder", rx = deg(82f), rz = deg(-28f)),
                    "LeftElbow" to RbxJointPose.fromEuler("LeftElbow", rx = deg(48f)),
                    "RightShoulder" to RbxJointPose.fromEuler("RightShoulder", rx = deg(20f), rz = deg(22f)),
                    "RightElbow" to RbxJointPose.fromEuler("RightElbow", rx = deg(58f)),
                    "LeftHip" to RbxJointPose.fromEuler("LeftHip", rx = deg(22f), rz = deg(-8f)),
                    "LeftKnee" to RbxJointPose.fromEuler("LeftKnee", rx = deg(-42f)),
                    "RightHip" to RbxJointPose.fromEuler("RightHip", rx = deg(4f)),
                    "RightKnee" to RbxJointPose.fromEuler("RightKnee", rx = deg(-12f)),
                ), rootOffsetY = 0.06f),
                RbxKeyframe(0.4f, mapOf(
                    "Waist" to RbxJointPose.fromEuler("Waist", rx = deg(-8f)),
                    "Neck" to RbxJointPose.fromEuler("Neck", rx = deg(6f)),
                    "LeftShoulder" to RbxJointPose.fromEuler("LeftShoulder", rx = deg(35f), rz = deg(-16f)),
                    "LeftElbow" to RbxJointPose.fromEuler("LeftElbow", rx = deg(45f)),
                    "RightShoulder" to RbxJointPose.fromEuler("RightShoulder", rx = deg(35f), rz = deg(16f)),
                    "RightElbow" to RbxJointPose.fromEuler("RightElbow", rx = deg(45f)),
                    "LeftHip" to RbxJointPose.fromEuler("LeftHip", rx = deg(16f)),
                    "LeftKnee" to RbxJointPose.fromEuler("LeftKnee", rx = deg(-32f)),
                    "RightHip" to RbxJointPose.fromEuler("RightHip", rx = deg(16f)),
                    "RightKnee" to RbxJointPose.fromEuler("RightKnee", rx = deg(-32f)),
                ), rootOffsetY = -0.10f),
                RbxKeyframe(0.8f, mapOf(
                    "Waist" to RbxJointPose.fromEuler("Waist", ry = deg(16f), rz = deg(8f)),
                    "Neck" to RbxJointPose.fromEuler("Neck", ry = deg(-12f)),
                    "LeftShoulder" to RbxJointPose.fromEuler("LeftShoulder", rx = deg(20f), rz = deg(-22f)),
                    "LeftElbow" to RbxJointPose.fromEuler("LeftElbow", rx = deg(58f)),
                    "RightShoulder" to RbxJointPose.fromEuler("RightShoulder", rx = deg(82f), rz = deg(28f)),
                    "RightElbow" to RbxJointPose.fromEuler("RightElbow", rx = deg(48f)),
                    "LeftHip" to RbxJointPose.fromEuler("LeftHip", rx = deg(4f)),
                    "LeftKnee" to RbxJointPose.fromEuler("LeftKnee", rx = deg(-12f)),
                    "RightHip" to RbxJointPose.fromEuler("RightHip", rx = deg(22f), rz = deg(8f)),
                    "RightKnee" to RbxJointPose.fromEuler("RightKnee", rx = deg(-42f)),
                ), rootOffsetY = 0.06f),
                RbxKeyframe(1.2f, mapOf(
                    "Waist" to RbxJointPose.fromEuler("Waist", rx = deg(-8f)),
                    "Neck" to RbxJointPose.fromEuler("Neck", rx = deg(6f)),
                    "LeftShoulder" to RbxJointPose.fromEuler("LeftShoulder", rx = deg(35f), rz = deg(-16f)),
                    "LeftElbow" to RbxJointPose.fromEuler("LeftElbow", rx = deg(45f)),
                    "RightShoulder" to RbxJointPose.fromEuler("RightShoulder", rx = deg(35f), rz = deg(16f)),
                    "RightElbow" to RbxJointPose.fromEuler("RightElbow", rx = deg(45f)),
                    "LeftHip" to RbxJointPose.fromEuler("LeftHip", rx = deg(16f)),
                    "LeftKnee" to RbxJointPose.fromEuler("LeftKnee", rx = deg(-32f)),
                    "RightHip" to RbxJointPose.fromEuler("RightHip", rx = deg(16f)),
                    "RightKnee" to RbxJointPose.fromEuler("RightKnee", rx = deg(-32f)),
                ), rootOffsetY = -0.10f),
                RbxKeyframe(1.6f, mapOf(
                    "Waist" to RbxJointPose.fromEuler("Waist", ry = deg(-16f), rz = deg(-8f)),
                    "Neck" to RbxJointPose.fromEuler("Neck", ry = deg(12f)),
                    "LeftShoulder" to RbxJointPose.fromEuler("LeftShoulder", rx = deg(82f), rz = deg(-28f)),
                    "LeftElbow" to RbxJointPose.fromEuler("LeftElbow", rx = deg(48f)),
                    "RightShoulder" to RbxJointPose.fromEuler("RightShoulder", rx = deg(20f), rz = deg(22f)),
                    "RightElbow" to RbxJointPose.fromEuler("RightElbow", rx = deg(58f)),
                    "LeftHip" to RbxJointPose.fromEuler("LeftHip", rx = deg(22f), rz = deg(-8f)),
                    "LeftKnee" to RbxJointPose.fromEuler("LeftKnee", rx = deg(-42f)),
                    "RightHip" to RbxJointPose.fromEuler("RightHip", rx = deg(4f)),
                    "RightKnee" to RbxJointPose.fromEuler("RightKnee", rx = deg(-12f)),
                ), rootOffsetY = 0.06f),
            ),
        )
    }

    private fun cheerSequence(rigType: AvatarType, uri: String): RbxKeyframeSequence {
        if (rigType == AvatarType.R6) {
            return RbxKeyframeSequence(
                name = "R6_Cheer",
                rbxAssetId = uri,
                rigType = AvatarType.R6,
                priority = AnimationPriority.ACTION,
                looped = false,
                duration = 1.5f,
                keyframes = listOf(
                    RbxKeyframe(0.0f, mapOf(
                        "Left Shoulder" to RbxJointPose.fromEuler("Left Shoulder", rx = deg(15f), rz = deg(-6f)),
                        "Right Shoulder" to RbxJointPose.fromEuler("Right Shoulder", rx = deg(15f), rz = deg(6f)),
                    )),
                    RbxKeyframe(0.45f, mapOf(
                        "Neck" to RbxJointPose.fromEuler("Neck", rx = deg(14f)),
                        "Left Shoulder" to RbxJointPose.fromEuler("Left Shoulder", rx = deg(152f), rz = deg(-24f)),
                        "Right Shoulder" to RbxJointPose.fromEuler("Right Shoulder", rx = deg(152f), rz = deg(24f)),
                    ), rootOffsetY = 0.28f),
                    RbxKeyframe(0.95f, mapOf(
                        "Neck" to RbxJointPose.fromEuler("Neck", rx = deg(12f)),
                        "Left Shoulder" to RbxJointPose.fromEuler("Left Shoulder", rx = deg(138f), rz = deg(-18f)),
                        "Right Shoulder" to RbxJointPose.fromEuler("Right Shoulder", rx = deg(138f), rz = deg(18f)),
                    ), rootOffsetY = 0.16f),
                    RbxKeyframe(1.5f, mapOf(
                        "Left Shoulder" to RbxJointPose.fromEuler("Left Shoulder", rx = deg(0f), rz = deg(-4f)),
                        "Right Shoulder" to RbxJointPose.fromEuler("Right Shoulder", rx = deg(0f), rz = deg(4f)),
                    ), rootOffsetY = 0f),
                ),
            )
        }
        return RbxKeyframeSequence(
            name = "R15_Cheer",
            rbxAssetId = uri,
            rigType = AvatarType.R15,
            priority = AnimationPriority.ACTION,
            looped = false,
            duration = 1.55f,
            keyframes = listOf(
                RbxKeyframe(0.0f, mapOf(
                    "LeftShoulder" to RbxJointPose.fromEuler("LeftShoulder", rx = deg(22f), rz = deg(-8f)),
                    "RightShoulder" to RbxJointPose.fromEuler("RightShoulder", rx = deg(22f), rz = deg(8f)),
                )),
                RbxKeyframe(0.42f, mapOf(
                    "Neck" to RbxJointPose.fromEuler("Neck", rx = deg(16f)),
                    "LeftShoulder" to RbxJointPose.fromEuler("LeftShoulder", rx = deg(154f), rz = deg(-24f)),
                    "LeftElbow" to RbxJointPose.fromEuler("LeftElbow", rx = deg(14f)),
                    "RightShoulder" to RbxJointPose.fromEuler("RightShoulder", rx = deg(154f), rz = deg(24f)),
                    "RightElbow" to RbxJointPose.fromEuler("RightElbow", rx = deg(14f)),
                    "LeftHip" to RbxJointPose.fromEuler("LeftHip", rx = deg(14f)),
                    "LeftKnee" to RbxJointPose.fromEuler("LeftKnee", rx = deg(-28f)),
                    "RightHip" to RbxJointPose.fromEuler("RightHip", rx = deg(14f)),
                    "RightKnee" to RbxJointPose.fromEuler("RightKnee", rx = deg(-28f)),
                ), rootOffsetY = 0.28f),
                RbxKeyframe(0.95f, mapOf(
                    "Neck" to RbxJointPose.fromEuler("Neck", rx = deg(10f)),
                    "LeftShoulder" to RbxJointPose.fromEuler("LeftShoulder", rx = deg(138f), rz = deg(-18f)),
                    "LeftElbow" to RbxJointPose.fromEuler("LeftElbow", rx = deg(22f)),
                    "RightShoulder" to RbxJointPose.fromEuler("RightShoulder", rx = deg(138f), rz = deg(18f)),
                    "RightElbow" to RbxJointPose.fromEuler("RightElbow", rx = deg(22f)),
                ), rootOffsetY = 0.14f),
                RbxKeyframe(1.55f, mapOf(
                    "LeftShoulder" to RbxJointPose.fromEuler("LeftShoulder", rx = deg(0f), rz = deg(-6f)),
                    "RightShoulder" to RbxJointPose.fromEuler("RightShoulder", rx = deg(0f), rz = deg(6f)),
                ), rootOffsetY = 0f),
            ),
        )
    }

    private fun pointSequence(rigType: AvatarType, uri: String): RbxKeyframeSequence {
        if (rigType == AvatarType.R6) {
            return RbxKeyframeSequence(
                name = "R6_Point",
                rbxAssetId = uri,
                rigType = AvatarType.R6,
                priority = AnimationPriority.ACTION,
                looped = false,
                duration = 1.4f,
                keyframes = listOf(
                    RbxKeyframe(0.0f, mapOf("Right Shoulder" to RbxJointPose.fromEuler("Right Shoulder", rx = deg(20f)))),
                    RbxKeyframe(0.32f, mapOf(
                        "RootJoint" to RbxJointPose.fromEuler("RootJoint", ry = deg(10f)),
                        "Neck" to RbxJointPose.fromEuler("Neck", ry = deg(-8f)),
                        "Right Shoulder" to RbxJointPose.fromEuler("Right Shoulder", rx = deg(-88f), rz = deg(8f)),
                    )),
                    RbxKeyframe(1.05f, mapOf(
                        "RootJoint" to RbxJointPose.fromEuler("RootJoint", ry = deg(10f)),
                        "Neck" to RbxJointPose.fromEuler("Neck", ry = deg(-8f)),
                        "Right Shoulder" to RbxJointPose.fromEuler("Right Shoulder", rx = deg(-88f), rz = deg(8f)),
                    )),
                    RbxKeyframe(1.4f, mapOf("Right Shoulder" to RbxJointPose.fromEuler("Right Shoulder", rx = deg(0f)))),
                ),
            )
        }
        return RbxKeyframeSequence(
            name = "R15_Point",
            rbxAssetId = uri,
            rigType = AvatarType.R15,
            priority = AnimationPriority.ACTION,
            looped = false,
            duration = 1.45f,
            keyframes = listOf(
                RbxKeyframe(0.0f, mapOf("RightShoulder" to RbxJointPose.fromEuler("RightShoulder", rx = deg(-18f)))),
                RbxKeyframe(0.32f, mapOf(
                    "Waist" to RbxJointPose.fromEuler("Waist", ry = deg(12f)),
                    "Neck" to RbxJointPose.fromEuler("Neck", ry = deg(-10f)),
                    "RightShoulder" to RbxJointPose.fromEuler("RightShoulder", rx = deg(-86f), rz = deg(6f)),
                    "RightElbow" to RbxJointPose.fromEuler("RightElbow", rx = deg(-6f)),
                )),
                RbxKeyframe(1.08f, mapOf(
                    "Waist" to RbxJointPose.fromEuler("Waist", ry = deg(12f)),
                    "Neck" to RbxJointPose.fromEuler("Neck", ry = deg(-10f)),
                    "RightShoulder" to RbxJointPose.fromEuler("RightShoulder", rx = deg(-86f), rz = deg(6f)),
                    "RightElbow" to RbxJointPose.fromEuler("RightElbow", rx = deg(-6f)),
                )),
                RbxKeyframe(1.45f, mapOf("RightShoulder" to RbxJointPose.fromEuler("RightShoulder", rx = deg(0f)))),
            ),
        )
    }

    private fun laughSequence(rigType: AvatarType, uri: String): RbxKeyframeSequence {
        if (rigType == AvatarType.R6) {
            return RbxKeyframeSequence(
                name = "R6_Laugh",
                rbxAssetId = uri,
                rigType = AvatarType.R6,
                priority = AnimationPriority.ACTION,
                looped = false,
                duration = 1.6f,
                keyframes = listOf(
                    RbxKeyframe(0.0f, mapOf(
                        "RootJoint" to RbxJointPose.fromEuler("RootJoint", rx = deg(10f)),
                        "Neck" to RbxJointPose.fromEuler("Neck", rx = deg(-12f)),
                        "Left Shoulder" to RbxJointPose.fromEuler("Left Shoulder", rx = deg(-32f), rz = deg(18f)),
                        "Right Shoulder" to RbxJointPose.fromEuler("Right Shoulder", rx = deg(-32f), rz = deg(-18f)),
                    )),
                    RbxKeyframe(0.35f, mapOf(
                        "RootJoint" to RbxJointPose.fromEuler("RootJoint", rx = deg(18f)),
                        "Neck" to RbxJointPose.fromEuler("Neck", rx = deg(-18f)),
                        "Left Shoulder" to RbxJointPose.fromEuler("Left Shoulder", rx = deg(-42f), rz = deg(22f)),
                        "Right Shoulder" to RbxJointPose.fromEuler("Right Shoulder", rx = deg(-42f), rz = deg(-22f)),
                    ), rootOffsetY = 0.06f),
                    RbxKeyframe(0.70f, mapOf(
                        "RootJoint" to RbxJointPose.fromEuler("RootJoint", rx = deg(8f)),
                        "Neck" to RbxJointPose.fromEuler("Neck", rx = deg(-10f)),
                        "Left Shoulder" to RbxJointPose.fromEuler("Left Shoulder", rx = deg(-28f), rz = deg(16f)),
                        "Right Shoulder" to RbxJointPose.fromEuler("Right Shoulder", rx = deg(-28f), rz = deg(-16f)),
                    )),
                    RbxKeyframe(1.05f, mapOf(
                        "RootJoint" to RbxJointPose.fromEuler("RootJoint", rx = deg(18f)),
                        "Neck" to RbxJointPose.fromEuler("Neck", rx = deg(-18f)),
                        "Left Shoulder" to RbxJointPose.fromEuler("Left Shoulder", rx = deg(-40f), rz = deg(22f)),
                        "Right Shoulder" to RbxJointPose.fromEuler("Right Shoulder", rx = deg(-40f), rz = deg(-22f)),
                    ), rootOffsetY = 0.06f),
                    RbxKeyframe(1.6f, mapOf("RootJoint" to RbxJointPose.fromEuler("RootJoint"))),
                ),
            )
        }
        return RbxKeyframeSequence(
            name = "R15_Laugh",
            rbxAssetId = uri,
            rigType = AvatarType.R15,
            priority = AnimationPriority.ACTION,
            looped = false,
            duration = 1.6f,
            keyframes = listOf(
                RbxKeyframe(0.0f, mapOf(
                    "Waist" to RbxJointPose.fromEuler("Waist", rx = deg(12f)),
                    "Neck" to RbxJointPose.fromEuler("Neck", rx = deg(-14f)),
                    "LeftShoulder" to RbxJointPose.fromEuler("LeftShoulder", rx = deg(-36f), rz = deg(14f)),
                    "LeftElbow" to RbxJointPose.fromEuler("LeftElbow", rx = deg(-46f)),
                    "RightShoulder" to RbxJointPose.fromEuler("RightShoulder", rx = deg(-36f), rz = deg(-14f)),
                    "RightElbow" to RbxJointPose.fromEuler("RightElbow", rx = deg(-46f)),
                )),
                RbxKeyframe(0.38f, mapOf(
                    "Waist" to RbxJointPose.fromEuler("Waist", rx = deg(20f)),
                    "Neck" to RbxJointPose.fromEuler("Neck", rx = deg(-20f)),
                    "LeftShoulder" to RbxJointPose.fromEuler("LeftShoulder", rx = deg(-44f), rz = deg(16f)),
                    "LeftElbow" to RbxJointPose.fromEuler("LeftElbow", rx = deg(-56f)),
                    "RightShoulder" to RbxJointPose.fromEuler("RightShoulder", rx = deg(-44f), rz = deg(-16f)),
                    "RightElbow" to RbxJointPose.fromEuler("RightElbow", rx = deg(-56f)),
                ), rootOffsetY = 0.07f),
                RbxKeyframe(0.76f, mapOf(
                    "Waist" to RbxJointPose.fromEuler("Waist", rx = deg(10f)),
                    "Neck" to RbxJointPose.fromEuler("Neck", rx = deg(-12f)),
                    "LeftShoulder" to RbxJointPose.fromEuler("LeftShoulder", rx = deg(-32f), rz = deg(14f)),
                    "LeftElbow" to RbxJointPose.fromEuler("LeftElbow", rx = deg(-42f)),
                    "RightShoulder" to RbxJointPose.fromEuler("RightShoulder", rx = deg(-32f), rz = deg(-14f)),
                    "RightElbow" to RbxJointPose.fromEuler("RightElbow", rx = deg(-42f)),
                )),
                RbxKeyframe(1.14f, mapOf(
                    "Waist" to RbxJointPose.fromEuler("Waist", rx = deg(20f)),
                    "Neck" to RbxJointPose.fromEuler("Neck", rx = deg(-20f)),
                    "LeftShoulder" to RbxJointPose.fromEuler("LeftShoulder", rx = deg(-44f), rz = deg(16f)),
                    "LeftElbow" to RbxJointPose.fromEuler("LeftElbow", rx = deg(-56f)),
                    "RightShoulder" to RbxJointPose.fromEuler("RightShoulder", rx = deg(-44f), rz = deg(-16f)),
                    "RightElbow" to RbxJointPose.fromEuler("RightElbow", rx = deg(-56f)),
                ), rootOffsetY = 0.07f),
                RbxKeyframe(1.6f, mapOf("Waist" to RbxJointPose.fromEuler("Waist"))),
            ),
        )
    }
}
