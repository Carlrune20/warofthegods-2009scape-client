package rts.render;

import com.jogamp.opengl.GL2;
import rt4.GlRenderer;
import rt4.GlVertexBufferObject;
import rt4.MaterialManager;
import rt4.Preferences;
import rt4.Rasteriser;

import java.nio.ByteBuffer;

/**
 * The GPU copy of one region's batched geometry: one vertex buffer and one index buffer, with the
 * triangles in draw groups and, inside each group, in 8x8 chunk order. Drawing a region is a handful
 * of glDrawElements calls instead of one call per model.
 */
public final class RegionMesh {

	/** Geometry built off the GL thread, waiting to be uploaded. */
	public static final class Data {
		ByteBuffer vertices;
		ByteBuffer indices;
		Group[] groups;
		int triangleCount;
	}

	/** Triangles that share GL state. */
	public static final class Group {
		int texture;
		boolean transparent;
		/** Emissive triangles (fire, lava, glowing eyes): the hook for a future glow/bloom pass. */
		boolean emissive;
		/** Index buffer offset of each chunk's triangles, in indices; chunkStart[64] is the end. */
		int[] chunkStart;
	}

	private Data data;
	private GlVertexBufferObject vertexVbo;
	private GlVertexBufferObject indexVbo;
	private Group[] groups;
	public final int triangleCount;

	RegionMesh(Data data) {
		this.data = data;
		this.groups = data.groups;
		this.triangleCount = data.triangleCount;
	}

	private void upload() {
		if (vertexVbo != null || data == null || !GlRenderer.arbVboSupported) {
			return;
		}
		vertexVbo = new GlVertexBufferObject();
		vertexVbo.setArrayBuffer(data.vertices);
		indexVbo = new GlVertexBufferObject();
		indexVbo.setElementArrayBuffer(data.indices);
		// The GPU has it now; keep nothing on the Java heap.
		data = null;
	}

	/**
	 * Draws the groups of one pass. Chunks whose bit is set in {@code hiddenChunks} are skipped.
	 *
	 * @param transparentPass false for opaque groups, true for transparent ones
	 * @param emissiveOnly    draw only emissive groups (for a future glow pass)
	 */
	void draw(long hiddenChunks, boolean transparentPass, boolean emissiveOnly) {
		upload();
		GL2 gl = GlRenderer.gl;
		boolean vbo = vertexVbo != null;
		int stride = MeshBuilder.STRIDE;
		if (vbo) {
			vertexVbo.bindArray();
			gl.glVertexPointer(3, GL2.GL_FLOAT, stride, 0L);
			gl.glColorPointer(4, GL2.GL_UNSIGNED_BYTE, stride, 12L);
			if (Preferences.highDetailLighting) {
				gl.glNormalPointer(GL2.GL_FLOAT, stride, 16L);
			}
			gl.glTexCoordPointer(2, GL2.GL_FLOAT, stride, 28L);
			indexVbo.bindElementArray();
		} else {
			if (GlRenderer.arbVboSupported) {
				gl.glBindBuffer(GL2.GL_ARRAY_BUFFER, 0);
				gl.glBindBuffer(GL2.GL_ELEMENT_ARRAY_BUFFER, 0);
			}
			ByteBuffer v = data.vertices;
			v.position(0);
			gl.glVertexPointer(3, GL2.GL_FLOAT, stride, v);
			v.position(12);
			gl.glColorPointer(4, GL2.GL_UNSIGNED_BYTE, stride, v);
			if (Preferences.highDetailLighting) {
				v.position(16);
				gl.glNormalPointer(GL2.GL_FLOAT, stride, v);
			}
			v.position(28);
			gl.glTexCoordPointer(2, GL2.GL_FLOAT, stride, v);
			v.position(0);
		}
		for (Group group : groups) {
			if (group.transparent != transparentPass || emissiveOnly && !group.emissive) {
				continue;
			}
			boolean bound = false;
			int c = 0;
			while (c < MeshBuilder.CHUNKS) {
				if ((hiddenChunks >>> c & 1L) != 0 || group.chunkStart[c] == group.chunkStart[c + 1]) {
					c++;
					continue;
				}
				// Merge neighbouring visible chunks into one draw call.
				int start = group.chunkStart[c];
				int end = group.chunkStart[c + 1];
				c++;
				while (c < MeshBuilder.CHUNKS && (hiddenChunks >>> c & 1L) == 0) {
					end = group.chunkStart[c + 1];
					c++;
				}
				if (end == start) {
					continue;
				}
				if (!bound) {
					if (group.texture == -1) {
						GlRenderer.setTextureId(-1);
						MaterialManager.setMaterial(0, 0);
					} else {
						Rasteriser.textureProvider.bindTexture(group.texture);
					}
					bound = true;
				}
				if (vbo) {
					gl.glDrawElements(GL2.GL_TRIANGLES, end - start, GL2.GL_UNSIGNED_INT, start * 4L);
				} else {
					ByteBuffer idx = data.indices;
					idx.position(start * 4);
					gl.glDrawElements(GL2.GL_TRIANGLES, end - start, GL2.GL_UNSIGNED_INT, idx);
					idx.position(0);
				}
			}
		}
		if (GlRenderer.arbVboSupported) {
			gl.glBindBuffer(GL2.GL_ARRAY_BUFFER, 0);
			gl.glBindBuffer(GL2.GL_ELEMENT_ARRAY_BUFFER, 0);
		}
	}
}
