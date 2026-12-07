package rts.render;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds the geometry of one 64x64 region on the CPU: one vertex array and triangles sorted into
 * draw groups (texture, transparency, emissive) and, inside each group, by 8x8 chunk. The chunk
 * order lets {@link RegionMesh} skip the chunks the classic scene renderer is drawing.
 *
 * <p>Vertex layout (36 bytes), the same as the client's own HD models and tiles:
 * position 3 floats, colour 4 bytes RGBA, normal 3 floats, texture coordinates 2 floats.
 */
public final class MeshBuilder implements MeshSink {

	public static final int STRIDE = 36;
	public static final int CHUNKS = 64;

	private ByteBuffer vertices = ByteBuffer.allocate(64 * 1024).order(ByteOrder.nativeOrder());
	private int vertexCount = 0;

	/** Group key -> per chunk triangle index lists. */
	private final Map<Long, IntList[]> groups = new HashMap<Long, IntList[]>();

	private int chunk = 0;
	private boolean emissive = false;

	/** Chunk (0-63, x * 8 + y inside the region) that following triangles belong to. */
	public void setChunk(int chunk) {
		this.chunk = chunk;
	}

	/** Marks following triangles as emissive (see {@link Emissive}). */
	public void setEmissive(boolean emissive) {
		this.emissive = emissive;
	}

	public int vertexCount() {
		return vertexCount;
	}

	@Override
	public int vertex(float x, float height, float y, int rgba, float nx, float ny, float nz, float u, float v) {
		if (vertices.remaining() < STRIDE) {
			ByteBuffer bigger = ByteBuffer.allocate(vertices.capacity() * 2).order(ByteOrder.nativeOrder());
			vertices.flip();
			bigger.put(vertices);
			vertices = bigger;
		}
		vertices.putFloat(x);
		vertices.putFloat(height);
		vertices.putFloat(y);
		// Colour bytes in memory order R, G, B, A whatever the platform byte order.
		vertices.put((byte) (rgba >>> 24));
		vertices.put((byte) (rgba >>> 16));
		vertices.put((byte) (rgba >>> 8));
		vertices.put((byte) rgba);
		vertices.putFloat(nx);
		vertices.putFloat(ny);
		vertices.putFloat(nz);
		vertices.putFloat(u);
		vertices.putFloat(v);
		return vertexCount++;
	}

	@Override
	public void triangle(int texture, boolean transparent, int a, int b, int c) {
		long key = groupKey(texture, transparent, emissive || Emissive.isEmissiveTexture(texture));
		IntList[] perChunk = groups.get(key);
		if (perChunk == null) {
			perChunk = new IntList[CHUNKS];
			groups.put(key, perChunk);
		}
		IntList list = perChunk[chunk];
		if (list == null) {
			list = new IntList();
			perChunk[chunk] = list;
		}
		list.add(a);
		list.add(b);
		list.add(c);
	}

	static long groupKey(int texture, boolean transparent, boolean emissive) {
		return (long) (texture + 1) | (transparent ? 1L << 32 : 0L) | (emissive ? 1L << 33 : 0L);
	}

	/** Packs everything into direct buffers ready for upload. Returns null if there is nothing to draw. */
	public RegionMesh.Data finish() {
		if (vertexCount == 0 || groups.isEmpty()) {
			return null;
		}
		List<Long> keys = new ArrayList<Long>(groups.keySet());
		// Opaque first, then transparent; inside that, by texture so state changes stay low.
		Collections.sort(keys, new java.util.Comparator<Long>() {
			@Override
			public int compare(Long a, Long b) {
				long ta = a >>> 32 & 1L;
				long tb = b >>> 32 & 1L;
				if (ta != tb) {
					return ta < tb ? -1 : 1;
				}
				return a.compareTo(b);
			}
		});
		int indexCount = 0;
		for (IntList[] perChunk : groups.values()) {
			for (IntList list : perChunk) {
				if (list != null) {
					indexCount += list.size;
				}
			}
		}
		ByteBuffer indices = ByteBuffer.allocateDirect(indexCount * 4).order(ByteOrder.nativeOrder());
		RegionMesh.Group[] out = new RegionMesh.Group[keys.size()];
		int offset = 0;
		for (int g = 0; g < keys.size(); g++) {
			long key = keys.get(g);
			IntList[] perChunk = groups.get(key);
			RegionMesh.Group group = new RegionMesh.Group();
			group.texture = (int) (key & 0xFFFFFFFFL) - 1;
			group.transparent = (key & (1L << 32)) != 0;
			group.emissive = (key & (1L << 33)) != 0;
			group.chunkStart = new int[CHUNKS + 1];
			for (int c = 0; c < CHUNKS; c++) {
				group.chunkStart[c] = offset;
				IntList list = perChunk[c];
				if (list != null) {
					for (int i = 0; i < list.size; i++) {
						indices.putInt(list.data[i]);
					}
					offset += list.size;
				}
			}
			group.chunkStart[CHUNKS] = offset;
			out[g] = group;
		}
		indices.flip();
		ByteBuffer direct = ByteBuffer.allocateDirect(vertexCount * STRIDE).order(ByteOrder.nativeOrder());
		vertices.flip();
		direct.put(vertices);
		direct.flip();
		RegionMesh.Data data = new RegionMesh.Data();
		data.vertices = direct;
		data.indices = indices;
		data.groups = out;
		data.triangleCount = indexCount / 3;
		return data;
	}

	/** Minimal growable int array. */
	static final class IntList {
		int[] data = new int[48];
		int size = 0;

		void add(int value) {
			if (size == data.length) {
				int[] bigger = new int[size * 2];
				System.arraycopy(data, 0, bigger, 0, size);
				data = bigger;
			}
			data[size++] = value;
		}
	}
}
