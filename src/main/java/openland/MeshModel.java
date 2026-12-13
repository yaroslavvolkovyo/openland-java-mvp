package openland;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class MeshModel {
    private static final int MAX_VEHICLE_TRIANGLES = 20000;
    private static final int MAX_WEAPON_TRIANGLES = 9000;
    private static final float WEAPON_VOXEL_SIZE = 0.32f;
    private static final int[] MUSKET_GROUP_COLORS = {
            0xA5765D, 0x55595D, 0x64452F, 0x707579,
            0xB18168, 0x9E715A, 0x443329, 0x805B40
    };

    final float[] positions;
    final float[] uv;
    final int[] colors;
    final int[] textureIds;
    final Texture[] textures;

    private MeshModel(Builder builder, Texture[] textures) {
        positions = Arrays.copyOf(builder.positions, builder.positionCount);
        uv = Arrays.copyOf(builder.uv, builder.uvCount);
        colors = Arrays.copyOf(builder.colors, builder.triangleCount);
        textureIds = Arrays.copyOf(builder.textureIds, builder.triangleCount);
        this.textures = textures;
    }

    static MeshModel loadMinicab() {
        byte[] source = resource("/openland/models/minicab.obj");
        Texture texture = Texture.fromResource("/openland/models/minicab.png", true);
        return loadObj(source, ObjLayout.VEHICLE, texture, false);
    }

    static MeshModel loadMusket() {
        return loadObj(resource("/openland/models/musket.obj"), ObjLayout.WEAPON, null, true);
    }

    static MeshModel loadJeep() {
        return loadGlb(resource("/openland/models/jeep.glb"));
    }

    void draw(Renderer renderer, float x, float y, float z, float[] rotation) {
        for (int triangle = 0; triangle < colors.length; triangle++) {
            int p = triangle * 9;
            float x0 = x + rotation[0] * positions[p] + rotation[1] * positions[p + 1] + rotation[2] * positions[p + 2];
            float y0 = y + rotation[3] * positions[p] + rotation[4] * positions[p + 1] + rotation[5] * positions[p + 2];
            float z0 = z + rotation[6] * positions[p] + rotation[7] * positions[p + 1] + rotation[8] * positions[p + 2];
            float x1 = x + rotation[0] * positions[p + 3] + rotation[1] * positions[p + 4] + rotation[2] * positions[p + 5];
            float y1 = y + rotation[3] * positions[p + 3] + rotation[4] * positions[p + 4] + rotation[5] * positions[p + 5];
            float z1 = z + rotation[6] * positions[p + 3] + rotation[7] * positions[p + 4] + rotation[8] * positions[p + 5];
            float x2 = x + rotation[0] * positions[p + 6] + rotation[1] * positions[p + 7] + rotation[2] * positions[p + 8];
            float y2 = y + rotation[3] * positions[p + 6] + rotation[4] * positions[p + 7] + rotation[5] * positions[p + 8];
            float z2 = z + rotation[6] * positions[p + 6] + rotation[7] * positions[p + 7] + rotation[8] * positions[p + 8];
            int textureId = textureIds[triangle];
            if (textureId >= 0) {
                int t = triangle * 6;
                Texture texture = textures[textureId];
                renderer.triTextured(x0, y0, z0, x1, y1, z1, x2, y2, z2,
                        colors[triangle], uv[t], uv[t + 1], uv[t + 2], uv[t + 3], uv[t + 4], uv[t + 5],
                        texture, true);
            } else {
                renderer.tri(x0, y0, z0, x1, y1, z1, x2, y2, z2,
                        colors[triangle], 0, 0, 0, true);
            }
        }
    }

    private static MeshModel loadObj(byte[] source, ObjLayout layout, Texture texture, boolean groupColors) {
        int vertexCount = 0;
        int uvCount = 0;
        int totalTriangles = 0;
        try (BufferedReaderLines lines = new BufferedReaderLines(source)) {
            String line;
            while ((line = lines.readLine()) != null) {
                if (line.startsWith("v ")) {
                    vertexCount++;
                } else if (line.startsWith("vt ")) {
                    uvCount++;
                } else if (line.startsWith("f ")) {
                    totalTriangles += Math.max(0, fields(line).length - 3);
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not read OBJ model", e);
        }
        if (vertexCount == 0 || totalTriangles == 0) {
            throw new IllegalStateException("OBJ model has no vertices or faces");
        }

        float[] vertices = new float[vertexCount * 3];
        float[] texCoords = new float[uvCount * 2];
        float[] min = {Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY};
        float[] max = {Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY};
        int vertexIndex = 0;
        int uvIndex = 0;
        try (BufferedReaderLines lines = new BufferedReaderLines(source)) {
            String line;
            while ((line = lines.readLine()) != null) {
                if (line.startsWith("v ")) {
                    String[] values = fields(line);
                    int offset = vertexIndex++ * 3;
                    vertices[offset] = Float.parseFloat(values[1]);
                    vertices[offset + 1] = Float.parseFloat(values[2]);
                    vertices[offset + 2] = Float.parseFloat(values[3]);
                } else if (line.startsWith("vt ")) {
                    String[] values = fields(line);
                    int offset = uvIndex++ * 2;
                    texCoords[offset] = Float.parseFloat(values[1]);
                    texCoords[offset + 1] = Float.parseFloat(values[2]);
                } else if (line.startsWith("f ")) {
                    String[] face = fields(line);
                    for (int i = 1; i < face.length; i++) {
                        ObjIndex index = parseObjIndex(face[i], vertexIndex, uvIndex);
                        int offset = index.vertex * 3;
                        for (int axis = 0; axis < 3; axis++) {
                            min[axis] = Math.min(min[axis], vertices[offset + axis]);
                            max[axis] = Math.max(max[axis], vertices[offset + axis]);
                        }
                    }
                }
            }
        } catch (IOException | NumberFormatException e) {
            throw new IllegalStateException("Could not inspect OBJ faces", e);
        }
        if (!Float.isFinite(min[0]) || !Float.isFinite(min[1]) || !Float.isFinite(min[2])) {
            throw new IllegalStateException("OBJ model has no referenced vertices");
        }

        int triangleStride = 1;
        if (layout == ObjLayout.VEHICLE) {
            triangleStride = Math.max(1, (totalTriangles + MAX_VEHICLE_TRIANGLES - 1) / MAX_VEHICLE_TRIANGLES);
        }
        Builder builder = new Builder(Math.min(totalTriangles, layout == ObjLayout.WEAPON
                ? MAX_WEAPON_TRIANGLES : MAX_VEHICLE_TRIANGLES));
        float[] ranges = {max[0] - min[0], max[1] - min[1], max[2] - min[2]};
        vertexIndex = 0;
        uvIndex = 0;
        int triangleIndex = 0;
        int groupIndex = 0;
        boolean hasGroup = false;
        Map<Long, Integer> weaponVoxels = layout == ObjLayout.WEAPON ? new HashMap<>() : null;
        try (BufferedReaderLines lines = new BufferedReaderLines(source)) {
            String line;
            while ((line = lines.readLine()) != null) {
                if (line.startsWith("v ")) {
                    vertexIndex++;
                } else if (line.startsWith("vt ")) {
                    uvIndex++;
                } else if (line.startsWith("g ")) {
                    if (hasGroup) groupIndex++;
                    hasGroup = true;
                } else if (line.startsWith("f ")) {
                    String[] face = fields(line);
                    ObjIndex first = parseObjIndex(face[1], vertexIndex, uvIndex);
                    ObjIndex previous = parseObjIndex(face[2], vertexIndex, uvIndex);
                    for (int i = 3; i < face.length; i++) {
                        ObjIndex current = parseObjIndex(face[i], vertexIndex, uvIndex);
                        int color = groupColors
                                ? MUSKET_GROUP_COLORS[groupIndex % MUSKET_GROUP_COLORS.length]
                                : 0xFFFFFF;
                        if (layout == ObjLayout.WEAPON) {
                            addWeaponVoxel(weaponVoxels, vertices, first, previous, current, min, color);
                        } else if (triangleIndex % triangleStride == 0) {
                            addObjTriangle(builder, vertices, texCoords, first, previous, current,
                                    min, ranges, layout, texture, color);
                        }
                        triangleIndex++;
                        previous = current;
                    }
                }
            }
        } catch (IOException | NumberFormatException e) {
            throw new IllegalStateException("Could not parse OBJ model", e);
        }
        if (layout == ObjLayout.WEAPON) {
            builder = buildWeaponSurface(weaponVoxels, min, ranges);
        }
        Texture[] textures = texture == null ? new Texture[0] : new Texture[]{texture};
        return new MeshModel(builder, textures);
    }

    private static void addWeaponVoxel(Map<Long, Integer> voxels, float[] vertices,
                                       ObjIndex a, ObjIndex b, ObjIndex c, float[] min, int color) {
        int aOffset = a.vertex * 3, bOffset = b.vertex * 3, cOffset = c.vertex * 3;
        float cx = (vertices[aOffset] + vertices[bOffset] + vertices[cOffset]) / 3f;
        float cy = (vertices[aOffset + 1] + vertices[bOffset + 1] + vertices[cOffset + 1]) / 3f;
        float cz = (vertices[aOffset + 2] + vertices[bOffset + 2] + vertices[cOffset + 2]) / 3f;
        int gx = Math.max(0, (int) ((cx - min[0]) / WEAPON_VOXEL_SIZE));
        int gy = Math.max(0, (int) ((cy - min[1]) / WEAPON_VOXEL_SIZE));
        int gz = Math.max(0, (int) ((cz - min[2]) / WEAPON_VOXEL_SIZE));
        long key = ((long) gx << 12) | ((long) gy << 6) | gz;
        voxels.putIfAbsent(key, color);
    }

    private static Builder buildWeaponSurface(Map<Long, Integer> voxels, float[] min, float[] ranges) {
        Builder builder = new Builder(voxels.size() * 4);
        float hx = WEAPON_VOXEL_SIZE * 0.5f * 0.22f / ranges[2];
        float hy = WEAPON_VOXEL_SIZE * 0.5f * 0.31f / ranges[1];
        float hz = WEAPON_VOXEL_SIZE * 0.5f * 1.48f / ranges[0];
        for (Map.Entry<Long, Integer> entry : voxels.entrySet()) {
            long key = entry.getKey();
            int gx = (int) (key >> 12);
            int gy = (int) ((key >> 6) & 63);
            int gz = (int) (key & 63);
            float cx = -0.11f + (gz + 0.5f) * WEAPON_VOXEL_SIZE * 0.22f / ranges[2];
            float cy = -0.155f + (gy + 0.5f) * WEAPON_VOXEL_SIZE * 0.31f / ranges[1];
            float cz = -0.74f + (gx + 0.5f) * WEAPON_VOXEL_SIZE * 1.48f / ranges[0];
            int color = entry.getValue();
            if (gx == 0 || !voxels.containsKey(key - (1L << 12))) {
                addQuad(builder, cx - hx, cy - hy, cz - hz, cx - hx, cy + hy, cz - hz,
                        cx - hx, cy + hy, cz + hz, cx - hx, cy - hy, cz + hz, color);
            }
            if (!voxels.containsKey(key + (1L << 12))) {
                addQuad(builder, cx + hx, cy - hy, cz - hz, cx + hx, cy - hy, cz + hz,
                        cx + hx, cy + hy, cz + hz, cx + hx, cy + hy, cz - hz, color);
            }
            if (gy == 0 || !voxels.containsKey(key - (1L << 6))) {
                addQuad(builder, cx - hx, cy - hy, cz - hz, cx - hx, cy - hy, cz + hz,
                        cx + hx, cy - hy, cz + hz, cx + hx, cy - hy, cz - hz, color);
            }
            if (!voxels.containsKey(key + (1L << 6))) {
                addQuad(builder, cx - hx, cy + hy, cz - hz, cx + hx, cy + hy, cz - hz,
                        cx + hx, cy + hy, cz + hz, cx - hx, cy + hy, cz + hz, color);
            }
            if (gz == 0 || !voxels.containsKey(key - 1)) {
                addQuad(builder, cx - hx, cy - hy, cz - hz, cx + hx, cy - hy, cz - hz,
                        cx + hx, cy + hy, cz - hz, cx - hx, cy + hy, cz - hz, color);
            }
            if (!voxels.containsKey(key + 1)) {
                addQuad(builder, cx - hx, cy - hy, cz + hz, cx - hx, cy + hy, cz + hz,
                        cx + hx, cy + hy, cz + hz, cx + hx, cy - hy, cz + hz, color);
            }
        }
        return builder;
    }

    private static void addQuad(Builder builder,
                                float x0, float y0, float z0, float x1, float y1, float z1,
                                float x2, float y2, float z2, float x3, float y3, float z3, int color) {
        builder.add(new float[]{x0, y0, z0, x1, y1, z1, x2, y2, z2}, new float[6], color, -1);
        builder.add(new float[]{x0, y0, z0, x2, y2, z2, x3, y3, z3}, new float[6], color, -1);
    }

    private static void addObjTriangle(Builder builder, float[] vertices, float[] texCoords,
                                       ObjIndex a, ObjIndex b, ObjIndex c, float[] min, float[] ranges,
                                       ObjLayout layout, Texture texture, int color) {
        ObjIndex[] indices = {a, b, c};
        float[] points = new float[9];
        float[] tex = new float[6];
        boolean textured = texture != null;
        for (int vertex = 0; vertex < 3; vertex++) {
            int vertexOffset = indices[vertex].vertex * 3;
            float sx = vertices[vertexOffset], sy = vertices[vertexOffset + 1], sz = vertices[vertexOffset + 2];
            if (layout == ObjLayout.VEHICLE) {
                points[vertex * 3] = centered(sz, min[2], ranges[2], 1.72f);
                points[vertex * 3 + 1] = 0.14f + scaled(sy, min[1], ranges[1], 1.55f);
                points[vertex * 3 + 2] = centered(sx, min[0], ranges[0], 3.9f);
            } else {
                points[vertex * 3] = centered(sz, min[2], ranges[2], 0.22f);
                points[vertex * 3 + 1] = centered(sy, min[1], ranges[1], 0.31f);
                points[vertex * 3 + 2] = centered(sx, min[0], ranges[0], 1.48f);
            }
            if (indices[vertex].uv < 0 || texture == null) {
                textured = false;
            } else {
                int uvOffset = indices[vertex].uv * 2;
                tex[vertex * 2] = texCoords[uvOffset];
                tex[vertex * 2 + 1] = texCoords[uvOffset + 1];
            }
        }
        builder.add(points, tex, color, textured ? 0 : -1);
    }

    private static MeshModel loadGlb(byte[] file) {
        Glb glb = Glb.read(file);
        Map<String, Object> root = glb.json;
        List<Object> nodes = list(root.get("nodes"));
        List<Object> meshes = list(root.get("meshes"));
        List<Object> accessors = list(root.get("accessors"));
        List<Object> views = list(root.get("bufferViews"));
        if (glb.binary == null || nodes.isEmpty() || meshes.isEmpty()) {
            throw new IllegalStateException("GLB model is missing its scene or binary mesh data");
        }

        float[] min = {Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY};
        float[] max = {Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY};
        int totalTriangles = 0;
        for (Object nodeObject : nodes) {
            Map<String, Object> node = map(nodeObject);
            int meshIndex = integer(node.get("mesh"), -1);
            if (meshIndex < 0) continue;
            Map<String, Object> mesh = map(meshes.get(meshIndex));
            for (Object primitiveObject : list(mesh.get("primitives"))) {
                Map<String, Object> primitive = map(primitiveObject);
                if (integer(primitive.get("mode"), 4) != 4) continue;
                Map<String, Object> attributes = map(primitive.get("attributes"));
                int positionAccessor = integer(attributes.get("POSITION"), -1);
                if (positionAccessor < 0) continue;
                Accessor positions = new Accessor(accessors, views, positionAccessor, glb.binary);
                for (int i = 0; i < positions.count; i++) {
                    float[] point = transformNode(positions.vec3(i), node);
                    for (int axis = 0; axis < 3; axis++) {
                        min[axis] = Math.min(min[axis], point[axis]);
                        max[axis] = Math.max(max[axis], point[axis]);
                    }
                }
                int indexAccessor = integer(primitive.get("indices"), -1);
                totalTriangles += indexAccessor < 0 ? positions.count / 3
                        : new Accessor(accessors, views, indexAccessor, glb.binary).count / 3;
            }
        }
        if (totalTriangles == 0) throw new IllegalStateException("GLB model has no triangle meshes");

        TextureLookup textureLookup = loadGlbTextures(root, views, glb.binary);
        List<Object> materials = list(root.get("materials"));
        int[] materialColors = new int[materials.size()];
        int[] materialTextures = new int[materials.size()];
        Arrays.fill(materialTextures, -1);
        for (int i = 0; i < materials.size(); i++) {
            Map<String, Object> pbr = map(map(materials.get(i)).get("pbrMetallicRoughness"));
            List<Object> factor = list(pbr.get("baseColorFactor"));
            materialColors[i] = factor.size() >= 3
                    ? rgb(factor, 0, 255) : 0xFFFFFF;
            int textureIndex = integer(map(pbr.get("baseColorTexture")).get("index"), -1);
            if (textureIndex >= 0) {
                materialTextures[i] = textureLookup.textureForIndex(textureIndex);
            }
        }

        int stride = Math.max(1, (totalTriangles + MAX_VEHICLE_TRIANGLES - 1) / MAX_VEHICLE_TRIANGLES);
        Builder builder = new Builder(Math.min(totalTriangles, MAX_VEHICLE_TRIANGLES));
        int triangleIndex = 0;
        for (Object nodeObject : nodes) {
            Map<String, Object> node = map(nodeObject);
            int meshIndex = integer(node.get("mesh"), -1);
            if (meshIndex < 0) continue;
            Map<String, Object> mesh = map(meshes.get(meshIndex));
            for (Object primitiveObject : list(mesh.get("primitives"))) {
                Map<String, Object> primitive = map(primitiveObject);
                if (integer(primitive.get("mode"), 4) != 4) continue;
                Map<String, Object> attributes = map(primitive.get("attributes"));
                int positionAccessor = integer(attributes.get("POSITION"), -1);
                if (positionAccessor < 0) continue;
                Accessor positions = new Accessor(accessors, views, positionAccessor, glb.binary);
                Accessor texCoords = attributes.containsKey("TEXCOORD_0")
                        ? new Accessor(accessors, views, integer(attributes.get("TEXCOORD_0"), -1), glb.binary)
                        : null;
                int indexAccessor = integer(primitive.get("indices"), -1);
                Accessor indices = indexAccessor < 0 ? null
                        : new Accessor(accessors, views, indexAccessor, glb.binary);
                int vertexTotal = indices == null ? positions.count : indices.count;
                int material = integer(primitive.get("material"), -1);
                int color = material >= 0 && material < materialColors.length
                        ? materialColors[material] : 0xB9B9B9;
                int textureId = material >= 0 && material < materialTextures.length
                        ? materialTextures[material] : -1;
                for (int i = 0; i + 2 < vertexTotal; i += 3) {
                    if (triangleIndex % stride == 0) {
                        float[] points = new float[9];
                        float[] uv = new float[6];
                        boolean textured = texCoords != null && textureId >= 0;
                        for (int vertex = 0; vertex < 3; vertex++) {
                            int index = indices == null ? i + vertex : indices.unsigned(i + vertex);
                            float[] point = transformNode(positions.vec3(index), node);
                            points[vertex * 3] = centered(point[1], min[1], max[1] - min[1], 1.82f);
                            points[vertex * 3 + 1] = 0.12f + scaled(point[2], min[2], max[2] - min[2], 1.58f);
                            points[vertex * 3 + 2] = centered(point[0], min[0], max[0] - min[0], 4.1f);
                            if (textured) {
                                float[] coord = texCoords.vec2(index);
                                uv[vertex * 2] = coord[0];
                                uv[vertex * 2 + 1] = coord[1];
                            }
                        }
                        builder.add(points, uv, color, textured ? textureId : -1);
                    }
                    triangleIndex++;
                }
            }
        }
        return new MeshModel(builder, textureLookup.textures.toArray(new Texture[0]));
    }

    private static TextureLookup loadGlbTextures(Map<String, Object> root, List<Object> views, byte[] binary) {
        List<Object> images = list(root.get("images"));
        List<Object> gltfTextures = list(root.get("textures"));
        List<Object> materials = list(root.get("materials"));
        Map<Integer, Integer> imageToTexture = new HashMap<>();
        List<Texture> loaded = new ArrayList<>();
        int[] byGltfTexture = new int[gltfTextures.size()];
        Arrays.fill(byGltfTexture, -1);
        for (Object materialObject : materials) {
            Map<String, Object> pbr = map(map(materialObject).get("pbrMetallicRoughness"));
            int textureIndex = integer(map(pbr.get("baseColorTexture")).get("index"), -1);
            if (textureIndex < 0 || textureIndex >= gltfTextures.size()) continue;
            Map<String, Object> texture = map(gltfTextures.get(textureIndex));
            int source = integer(texture.get("source"), -1);
            if (source < 0 || source >= images.size()) continue;
            Integer loadedIndex = imageToTexture.get(source);
            if (loadedIndex == null) {
                Map<String, Object> image = map(images.get(source));
                int viewIndex = integer(image.get("bufferView"), -1);
                if (viewIndex < 0) {
                    throw new IllegalStateException("GLB base-color image is not embedded in the model");
                }
                Map<String, Object> view = map(views.get(viewIndex));
                int offset = integer(view.get("byteOffset"), 0);
                int length = integer(view.get("byteLength"), 0);
                Texture loadedTexture = Texture.fromBytes(binary, offset, length, true);
                loadedIndex = loaded.size();
                loaded.add(loadedTexture);
                imageToTexture.put(source, loadedIndex);
            }
            byGltfTexture[textureIndex] = loadedIndex;
        }
        return new TextureLookup(loaded, byGltfTexture);
    }

    private static float[] transformNode(float[] point, Map<String, Object> node) {
        List<Object> scale = list(node.get("scale"));
        float sx = scale.size() > 0 ? number(scale.get(0), 1f) : 1f;
        float sy = scale.size() > 1 ? number(scale.get(1), 1f) : 1f;
        float sz = scale.size() > 2 ? number(scale.get(2), 1f) : 1f;
        List<Object> rotation = list(node.get("rotation"));
        float qx = rotation.size() > 0 ? number(rotation.get(0), 0f) : 0f;
        float qy = rotation.size() > 1 ? number(rotation.get(1), 0f) : 0f;
        float qz = rotation.size() > 2 ? number(rotation.get(2), 0f) : 0f;
        float qw = rotation.size() > 3 ? number(rotation.get(3), 1f) : 1f;
        float vx = point[0] * sx, vy = point[1] * sy, vz = point[2] * sz;
        float tx = 2f * (qy * vz - qz * vy);
        float ty = 2f * (qz * vx - qx * vz);
        float tz = 2f * (qx * vy - qy * vx);
        float rx = vx + qw * tx + qy * tz - qz * ty;
        float ry = vy + qw * ty + qz * tx - qx * tz;
        float rz = vz + qw * tz + qx * ty - qy * tx;
        List<Object> translation = list(node.get("translation"));
        return new float[]{
                rx + (translation.size() > 0 ? number(translation.get(0), 0f) : 0f),
                ry + (translation.size() > 1 ? number(translation.get(1), 0f) : 0f),
                rz + (translation.size() > 2 ? number(translation.get(2), 0f) : 0f)
        };
    }

    private static ObjIndex parseObjIndex(String field, int vertexCount, int uvCount) {
        String[] parts = field.split("/", -1);
        int vertex = objIndex(parts[0], vertexCount);
        int uv = parts.length > 1 && !parts[1].isEmpty() ? objIndex(parts[1], uvCount) : -1;
        return new ObjIndex(vertex, uv);
    }

    private static int objIndex(String value, int count) {
        int index = Integer.parseInt(value);
        return index > 0 ? index - 1 : count + index;
    }

    private static String[] fields(String line) {
        return line.trim().split("\\s+");
    }

    private static float centered(float value, float min, float range, float target) {
        return range > 1e-8f ? (value - min) / range * target - target * 0.5f : 0f;
    }

    private static float scaled(float value, float min, float range, float target) {
        return range > 1e-8f ? (value - min) / range * target : 0f;
    }

    private static byte[] resource(String path) {
        try (InputStream input = MeshModel.class.getResourceAsStream(path)) {
            if (input == null) throw new IllegalStateException("Missing model resource: " + path);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            input.transferTo(output);
            return output.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Could not load model resource: " + path, e);
        }
    }

    private static int integer(Object value, int fallback) {
        return value instanceof Number ? ((Number) value).intValue() : fallback;
    }

    private static float number(Object value, float fallback) {
        return value instanceof Number ? ((Number) value).floatValue() : fallback;
    }

    private static Map<String, Object> map(Object value) {
        if (!(value instanceof Map)) return java.util.Collections.emptyMap();
        Map<String, Object> result = new HashMap<>();
        for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
            if (entry.getKey() instanceof String) {
                result.put((String) entry.getKey(), entry.getValue());
            }
        }
        return result;
    }

    private static List<Object> list(Object value) {
        if (!(value instanceof List)) return java.util.Collections.emptyList();
        return new ArrayList<>((List<?>) value);
    }

    private static int rgb(List<Object> values, int start, int fallback) {
        if (values.size() < start + 3) return fallback;
        int r = Math.max(0, Math.min(255, Math.round(number(values.get(start), 1f) * 255f)));
        int g = Math.max(0, Math.min(255, Math.round(number(values.get(start + 1), 1f) * 255f)));
        int b = Math.max(0, Math.min(255, Math.round(number(values.get(start + 2), 1f) * 255f)));
        return (r << 16) | (g << 8) | b;
    }

    private enum ObjLayout { VEHICLE, WEAPON }

    private static final class ObjIndex {
        final int vertex;
        final int uv;

        ObjIndex(int vertex, int uv) {
            this.vertex = vertex;
            this.uv = uv;
        }
    }

    private static final class Builder {
        float[] positions;
        float[] uv;
        int[] colors;
        int[] textureIds;
        int triangleCount;
        int positionCount;
        int uvCount;

        Builder(int capacity) {
            int initial = Math.max(1, capacity);
            positions = new float[initial * 9];
            uv = new float[initial * 6];
            colors = new int[initial];
            textureIds = new int[initial];
        }

        void add(float[] points, float[] tex, int color, int textureId) {
            ensureCapacity();
            System.arraycopy(points, 0, positions, positionCount, 9);
            System.arraycopy(tex, 0, uv, uvCount, 6);
            positionCount += 9;
            uvCount += 6;
            colors[triangleCount] = color;
            textureIds[triangleCount] = textureId;
            triangleCount++;
        }

        private void ensureCapacity() {
            if (triangleCount < colors.length) return;
            int capacity = Math.max(16, colors.length * 2);
            positions = Arrays.copyOf(positions, capacity * 9);
            uv = Arrays.copyOf(uv, capacity * 6);
            colors = Arrays.copyOf(colors, capacity);
            textureIds = Arrays.copyOf(textureIds, capacity);
        }
    }

    static final class Texture {
        final int width;
        final int height;
        final int[] pixels;
        final boolean flipV;

        private Texture(BufferedImage image, boolean flipV) {
            width = image.getWidth();
            height = image.getHeight();
            pixels = image.getRGB(0, 0, width, height, null, 0, width);
            this.flipV = flipV;
        }

        static Texture fromResource(String path, boolean flipV) {
            try (InputStream input = MeshModel.class.getResourceAsStream(path)) {
                if (input == null) throw new IllegalStateException("Missing texture resource: " + path);
                BufferedImage image = ImageIO.read(input);
                if (image == null) throw new IllegalStateException("Unsupported texture image: " + path);
                return new Texture(image, flipV);
            } catch (IOException e) {
                throw new IllegalStateException("Could not load texture resource: " + path, e);
            }
        }

        static Texture fromBytes(byte[] bytes, int offset, int length, boolean flipV) {
            if (offset < 0 || length <= 0 || offset + length > bytes.length) {
                throw new IllegalStateException("Invalid embedded texture range in GLB model");
            }
            try {
                BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes, offset, length));
                if (image == null) throw new IllegalStateException("Unsupported embedded GLB texture");
                return new Texture(image, flipV);
            } catch (IOException e) {
                throw new IllegalStateException("Could not decode embedded GLB texture", e);
            }
        }

        int sample(float u, float v) {
            u -= (float) Math.floor(u);
            v -= (float) Math.floor(v);
            if (flipV) v = 1f - v;
            int x = Math.min(width - 1, (int) (u * width));
            int y = Math.min(height - 1, (int) (v * height));
            return pixels[y * width + x];
        }
    }

    private static final class TextureLookup {
        final List<Texture> textures;
        final int[] byGltfTexture;

        TextureLookup(List<Texture> textures, int[] byGltfTexture) {
            this.textures = textures;
            this.byGltfTexture = byGltfTexture;
        }

        int textureForIndex(int index) {
            return index < 0 || index >= byGltfTexture.length ? -1 : byGltfTexture[index];
        }
    }

    private static final class Accessor {
        private final ByteBuffer data;
        private final int offset;
        private final int stride;
        private final int componentType;
        private final int components;
        final int count;

        Accessor(List<Object> accessors, List<Object> views, int accessorIndex, byte[] binary) {
            Map<String, Object> accessor = map(accessors.get(accessorIndex));
            Map<String, Object> view = map(views.get(integer(accessor.get("bufferView"), -1)));
            componentType = integer(accessor.get("componentType"), 0);
            components = componentCount((String) accessor.get("type"));
            count = integer(accessor.get("count"), 0);
            int componentSize = componentType == 5126 || componentType == 5125 ? 4
                    : componentType == 5123 ? 2 : 1;
            stride = integer(view.get("byteStride"), componentSize * components);
            offset = integer(view.get("byteOffset"), 0) + integer(accessor.get("byteOffset"), 0);
            data = ByteBuffer.wrap(binary).order(ByteOrder.LITTLE_ENDIAN);
        }

        float[] vec3(int index) {
            int p = offset + index * stride;
            return new float[]{data.getFloat(p), data.getFloat(p + 4), data.getFloat(p + 8)};
        }

        float[] vec2(int index) {
            int p = offset + index * stride;
            return new float[]{data.getFloat(p), data.getFloat(p + 4)};
        }

        int unsigned(int index) {
            int p = offset + index * stride;
            if (componentType == 5125) return data.getInt(p);
            if (componentType == 5123) return data.getShort(p) & 0xFFFF;
            if (componentType == 5121) return data.get(p) & 0xFF;
            throw new IllegalStateException("Unsupported GLB index component type: " + componentType);
        }

        private static int componentCount(String type) {
            if ("VEC2".equals(type)) return 2;
            if ("VEC3".equals(type)) return 3;
            if ("VEC4".equals(type)) return 4;
            if ("SCALAR".equals(type)) return 1;
            throw new IllegalStateException("Unsupported GLB accessor type: " + type);
        }
    }

    private static final class Glb {
        final Map<String, Object> json;
        final byte[] binary;

        private Glb(Map<String, Object> json, byte[] binary) {
            this.json = json;
            this.binary = binary;
        }

        static Glb read(byte[] file) {
            ByteBuffer data = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
            if (data.remaining() < 12 || data.getInt() != 0x46546C67) {
                throw new IllegalStateException("Invalid GLB model header");
            }
            int version = data.getInt();
            int length = data.getInt();
            if (version != 2 || length > file.length) {
                throw new IllegalStateException("Unsupported GLB model version or length");
            }
            Map<String, Object> json = null;
            byte[] binary = null;
            while (data.position() + 8 <= length) {
                int chunkLength = data.getInt();
                int chunkType = data.getInt();
                if (chunkLength < 0 || data.position() + chunkLength > length) {
                    throw new IllegalStateException("Invalid GLB chunk length");
                }
                if (chunkType == 0x4E4F534A) {
                    byte[] content = new byte[chunkLength];
                    data.get(content);
                    json = map(new JsonParser(new String(content, StandardCharsets.UTF_8)).parse());
                } else if (chunkType == 0x004E4942) {
                    binary = new byte[chunkLength];
                    data.get(binary);
                } else {
                    data.position(data.position() + chunkLength);
                }
            }
            if (json == null) throw new IllegalStateException("GLB model has no JSON chunk");
            return new Glb(json, binary);
        }
    }

    private static final class BufferedReaderLines implements AutoCloseable {
        private final java.io.BufferedReader reader;

        BufferedReaderLines(byte[] bytes) {
            reader = new java.io.BufferedReader(new java.io.InputStreamReader(
                    new ByteArrayInputStream(bytes), StandardCharsets.UTF_8));
        }

        String readLine() throws IOException {
            return reader.readLine();
        }

        @Override
        public void close() throws IOException {
            reader.close();
        }
    }

    private static final class JsonParser {
        private final String text;
        private int index;

        JsonParser(String text) {
            this.text = text;
        }

        Object parse() {
            Object value = value();
            whitespace();
            if (index != text.length()) throw new IllegalStateException("Unexpected data in GLB JSON");
            return value;
        }

        private Object value() {
            whitespace();
            if (index >= text.length()) throw new IllegalStateException("Unexpected end of GLB JSON");
            char current = text.charAt(index);
            if (current == '{') return object();
            if (current == '[') return array();
            if (current == '"') return string();
            if (current == 't') return literal("true", Boolean.TRUE);
            if (current == 'f') return literal("false", Boolean.FALSE);
            if (current == 'n') return literal("null", null);
            return number();
        }

        private Map<String, Object> object() {
            Map<String, Object> result = new HashMap<>();
            index++;
            whitespace();
            if (take('}')) return result;
            while (true) {
                whitespace();
                String key = string();
                whitespace();
                require(':');
                result.put(key, value());
                whitespace();
                if (take('}')) return result;
                require(',');
            }
        }

        private List<Object> array() {
            List<Object> result = new ArrayList<>();
            index++;
            whitespace();
            if (take(']')) return result;
            while (true) {
                result.add(value());
                whitespace();
                if (take(']')) return result;
                require(',');
            }
        }

        private String string() {
            require('"');
            StringBuilder result = new StringBuilder();
            while (index < text.length()) {
                char current = text.charAt(index++);
                if (current == '"') return result.toString();
                if (current != '\\') {
                    result.append(current);
                    continue;
                }
                if (index >= text.length()) break;
                char escaped = text.charAt(index++);
                switch (escaped) {
                    case '"': case '\\': case '/': result.append(escaped); break;
                    case 'b': result.append('\b'); break;
                    case 'f': result.append('\f'); break;
                    case 'n': result.append('\n'); break;
                    case 'r': result.append('\r'); break;
                    case 't': result.append('\t'); break;
                    case 'u':
                        if (index + 4 > text.length()) throw new IllegalStateException("Invalid GLB JSON escape");
                        result.append((char) Integer.parseInt(text.substring(index, index + 4), 16));
                        index += 4;
                        break;
                    default: throw new IllegalStateException("Invalid GLB JSON escape");
                }
            }
            throw new IllegalStateException("Unterminated string in GLB JSON");
        }

        private Object number() {
            int start = index;
            while (index < text.length() && "-+0123456789.eE".indexOf(text.charAt(index)) >= 0) index++;
            if (start == index) throw new IllegalStateException("Invalid value in GLB JSON");
            return Double.parseDouble(text.substring(start, index));
        }

        private Object literal(String literal, Object result) {
            if (!text.startsWith(literal, index)) throw new IllegalStateException("Invalid literal in GLB JSON");
            index += literal.length();
            return result;
        }

        private void whitespace() {
            while (index < text.length() && Character.isWhitespace(text.charAt(index))) index++;
        }

        private boolean take(char expected) {
            if (index < text.length() && text.charAt(index) == expected) {
                index++;
                return true;
            }
            return false;
        }

        private void require(char expected) {
            if (!take(expected)) throw new IllegalStateException("Invalid GLB JSON structure");
        }
    }
}
