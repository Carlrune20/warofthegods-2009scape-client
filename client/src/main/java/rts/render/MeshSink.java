package rts.render;

/** Receives geometry for a batched mesh. Vertices get consecutive indices, starting where the last left off. */
public interface MeshSink {

	/**
	 * Adds a vertex. Positions are in scene units: x east, height (negative is up), y north.
	 *
	 * @param rgba colour as 0xRRGGBBAA
	 * @return the vertex's index
	 */
	int vertex(float x, float height, float y, int rgba, float nx, float ny, float nz, float u, float v);

	/** Adds a triangle over three vertex indices, drawn with texture {@code texture} (-1 for none). */
	void triangle(int texture, boolean transparent, int a, int b, int c);
}
