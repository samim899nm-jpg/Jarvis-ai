package com.example.avatar

import android.content.Context
import org.json.JSONObject
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer

data class GlbHeaderInfo(
    val magic: Int,
    val version: Int,
    val totalLength: Int,
    val jsonChunkLength: Int,
    val binChunkLength: Int
)

data class GlbAvatarMesh(
    val vertexCount: Int,
    val indexCount: Int,
    val positions: FloatBuffer,
    val normals: FloatBuffer,
    val colors: FloatBuffer,
    val morphJawOpen: FloatBuffer,
    val morphBlink: FloatBuffer,
    val morphSmile: FloatBuffer,
    val morphBrowUp: FloatBuffer,
    val indices: IntBuffer
)

object GlbModelLoader {

    const val GLB_MAGIC = 0x46546C67 // "glTF"
    private const val CHUNK_JSON = 0x4E4F534A
    private const val CHUNK_BIN = 0x004E4942

    fun parseHeader(bytes: ByteArray): GlbHeaderInfo {
        require(bytes.size >= 28) { "Invalid GLB file: too small (${bytes.size} bytes)" }
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = buf.int
        val version = buf.int
        val totalLen = buf.int
        require(magic == GLB_MAGIC) { "Invalid GLB magic: 0x${magic.toString(16)}" }
        require(version == 2) { "Unsupported glTF version: $version" }
        val jsonLen = buf.int
        val jsonType = buf.int
        require(jsonType == CHUNK_JSON) { "Expected JSON chunk first" }
        val binHeaderOffset = 12 + 8 + jsonLen
        var binLen = 0
        if (bytes.size >= binHeaderOffset + 8) {
            buf.position(binHeaderOffset)
            binLen = buf.int
        }
        return GlbHeaderInfo(
            magic = magic,
            version = version,
            totalLength = totalLen,
            jsonChunkLength = jsonLen,
            binChunkLength = binLen
        )
    }

    fun loadFromAssets(context: Context, assetName: String = "jarvis_female_avatar.glb"): GlbAvatarMesh {
        return context.assets.open(assetName).use { loadFromStream(it) }
    }

    fun loadFromStream(input: InputStream): GlbAvatarMesh {
        val raw = input.readBytes()
        val header = parseHeader(raw)

        val jsonStart = 20
        val jsonBytes = raw.copyOfRange(jsonStart, jsonStart + header.jsonChunkLength)
        val root = JSONObject(String(jsonBytes, Charsets.UTF_8))

        val binHeaderOffset = jsonStart + header.jsonChunkLength
        val binBuf = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
        binBuf.position(binHeaderOffset)
        val binChunkLen = binBuf.int
        val binChunkType = binBuf.int
        require(binChunkType == CHUNK_BIN) { "Missing BIN chunk in GLB" }
        val binStart = binHeaderOffset + 8
        val binSlice = ByteBuffer.wrap(raw, binStart, binChunkLen).slice().order(ByteOrder.LITTLE_ENDIAN)

        val bufferViews = root.getJSONArray("bufferViews")
        val accessors = root.getJSONArray("accessors")
        val primitive = root.getJSONArray("meshes")
            .getJSONObject(0)
            .getJSONArray("primitives")
            .getJSONObject(0)

        val attributes = primitive.getJSONObject("attributes")
        val posAccIdx = attributes.getInt("POSITION")
        val normAccIdx = attributes.getInt("NORMAL")
        val colorAccIdx = attributes.getInt("COLOR_0")
        val idxAccIdx = primitive.getInt("indices")

        val vertexCount = accessors.getJSONObject(posAccIdx).getInt("count")
        val indexCount = accessors.getJSONObject(idxAccIdx).getInt("count")

        fun readFloatArray(accessorIndex: Int, floatsPerElem: Int): FloatBuffer {
            val acc = accessors.getJSONObject(accessorIndex)
            val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
            val offset = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
            val floatCount = acc.getInt("count") * floatsPerElem
            val out = ByteBuffer.allocateDirect(floatCount * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
            val reader = binSlice.duplicate().order(ByteOrder.LITTLE_ENDIAN)
            reader.position(offset)
            for (i in 0 until floatCount) {
                out.put(reader.float)
            }
            out.position(0)
            return out
        }

        fun readIndices(accessorIndex: Int): IntBuffer {
            val acc = accessors.getJSONObject(accessorIndex)
            val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
            val offset = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
            val componentType = acc.getInt("componentType")
            val count = acc.getInt("count")
            val out = ByteBuffer.allocateDirect(count * 4)
                .order(ByteOrder.nativeOrder())
                .asIntBuffer()
            val reader = binSlice.duplicate().order(ByteOrder.LITTLE_ENDIAN)
            reader.position(offset)
            if (componentType == 5123) { // UNSIGNED_SHORT
                for (i in 0 until count) out.put(reader.short.toInt() and 0xFFFF)
            } else { // UNSIGNED_INT (5125)
                for (i in 0 until count) out.put(reader.int)
            }
            out.position(0)
            return out
        }

        val targets = primitive.optJSONArray("targets")
        fun readMorphTarget(idx: Int): FloatBuffer {
            if (targets != null && idx < targets.length()) {
                val accIdx = targets.getJSONObject(idx).optInt("POSITION", -1)
                if (accIdx >= 0) return readFloatArray(accIdx, 3)
            }
            return ByteBuffer.allocateDirect(vertexCount * 3 * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
        }

        return GlbAvatarMesh(
            vertexCount = vertexCount,
            indexCount = indexCount,
            positions = readFloatArray(posAccIdx, 3),
            normals = readFloatArray(normAccIdx, 3),
            colors = readFloatArray(colorAccIdx, 4),
            morphJawOpen = readMorphTarget(0),
            morphBlink = readMorphTarget(1),
            morphSmile = readMorphTarget(2),
            morphBrowUp = readMorphTarget(3),
            indices = readIndices(idxAccIdx)
        )
    }
}
