package com.emman.immersivepetromachinery.client;

import com.emman.immersivepetromachinery.ImmersivePetroMachinery;
import com.emman.immersivepetromachinery.cargo.CargoHopperBlock;
import com.emman.immersivepetromachinery.cargo.CargoHopperBlockEntity;
import com.emman.immersivepetromachinery.registry.IPMBlockEntities;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.joml.Vector3f;

/** Private client opt-in. No artwork or external network access in the mod. */
@EventBusSubscriber(modid = ImmersivePetroMachinery.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class R61Renderer implements BlockEntityRenderer<CargoHopperBlockEntity> {
    private static final String SHA = "fc436c4019417b44851e3233de65d2c08a238ec4746f7020298bb79dd3dd8a4a";
    private record Vertex(Vector3f pos, float u, float v) {}
    private record Face(int texture, Vector3f normal, Vertex[] vertices) {}
    private record Key(float time, float x) {}
    private static final class Node {
        Vector3f pivot, rotation;
        List<Node> children = new ArrayList<>();
        List<Face> faces = new ArrayList<>();
        List<Key> keys = new ArrayList<>();
        float duration;

        float angle(float time) {
            if (keys.isEmpty()) return 0;
            float t = time % duration;
            Key a = keys.getFirst();
            for (int i = 1; i < keys.size(); i++) {
                Key b = keys.get(i);
                if (t <= b.time) return a.x + (b.x-a.x)*(t-a.time)/(b.time-a.time);
                a = b;
            }
            return a.x;
        }
    }

    private final List<Node> roots = new ArrayList<>();
    private final ResourceLocation[] textures = new ResourceLocation[8];
    private final float[] widths = new float[8], heights = new float[8];

    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(IPMBlockEntities.CARGO_HOPPER.get(), ctx -> new R61Renderer());
    }

    private R61Renderer() {
        String file = System.getenv("IHD_R61_PRIVATE_MODEL");
        if (file == null || file.isBlank()) return;
        try {
            byte[] bytes = Files.readAllBytes(Path.of(file));
            if (!SHA.equals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes))))
                throw new IOException("Expected production R61");
            JsonObject model = JsonParser.parseString(new String(bytes, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            int i = 0;
            for (var entry : model.getAsJsonArray("textures")) {
                var texture = entry.getAsJsonObject();
                widths[i] = texture.get("uv_width").getAsFloat();
                heights[i] = texture.get("uv_height").getAsFloat();
                byte[] png = Base64.getDecoder().decode(texture.get("source").getAsString().split(",",2)[1]);
                textures[i] = ResourceLocation.fromNamespaceAndPath(ImmersivePetroMachinery.MOD_ID, "private/r61_"+i);
                Minecraft.getInstance().getTextureManager().register(textures[i++], new DynamicTexture(NativeImage.read(png)));
            }
            Map<String, Node> nodes = new HashMap<>();
            for (String kind : List.of("groups","elements")) for (var entry : model.getAsJsonArray(kind)) {
                var e = entry.getAsJsonObject();
                Node node = new Node();
                nodes.put(e.get("uuid").getAsString(),node);
                node.pivot = vec(e.getAsJsonArray("origin"));
                node.rotation = vec(e.getAsJsonArray("rotation"));
                if (e.has("vertices")) mesh(node,e);
                else if (e.has("faces")) cube(node,e);
            }
            for (var clip : model.getAsJsonArray("animations")) {
                var anim = clip.getAsJsonObject();
                anim.getAsJsonObject("animators").entrySet().forEach(pair -> {
                    Node n = nodes.get(pair.getKey());
                    n.duration = anim.get("length").getAsFloat();
                    for (var k : pair.getValue().getAsJsonObject().getAsJsonArray("keyframes")) {
                        var key = k.getAsJsonObject();
                        n.keys.add(new Key(key.get("time").getAsFloat(),
                                key.getAsJsonArray("data_points").get(0).getAsJsonObject().get("x").getAsFloat()));
                    }
                });
            }
            link(nodes, roots, model.getAsJsonArray("outliner"));
            com.mojang.logging.LogUtils.getLogger().info("Private R61 verified and loaded, {} nodes", nodes.size());
        } catch (Exception error) {
            roots.clear();
            com.mojang.logging.LogUtils.getLogger().error("Private R61 failed to load", error);
        }
    }

    private static void link(Map<String,Node> nodes, List<Node> target, JsonArray entries) {
        for (var e : entries) {
            if (e.isJsonPrimitive()) target.add(nodes.get(e.getAsString()));
            else {
                var obj = e.getAsJsonObject();
                Node node = nodes.get(obj.get("uuid").getAsString());
                target.add(node);
                link(nodes,node.children,obj.getAsJsonArray("children"));
            }
        }
    }

    private static Vector3f vec(JsonArray a) {
        return a == null ? new Vector3f() : new Vector3f(a.get(0).getAsFloat(),a.get(1).getAsFloat(),a.get(2).getAsFloat());
    }

    private static void face(Node node, int texture, Vertex a, Vertex b, Vertex c, Vertex d) {
        Vector3f normal = new Vector3f(b.pos).sub(a.pos).cross(new Vector3f(c.pos).sub(a.pos)).normalize();
        node.faces.add(new Face(texture,normal,new Vertex[]{a,b,c,d}));
    }

    private static void mesh(Node node, JsonObject e) {
        var points = e.getAsJsonObject("vertices");
        for (var pair : e.getAsJsonObject("faces").entrySet()) {
            var f = pair.getValue().getAsJsonObject();
            List<Vertex> v = new ArrayList<>();
            for (var id : f.getAsJsonArray("vertices")) {
                var uv = f.getAsJsonObject("uv").getAsJsonArray(id.getAsString());
                v.add(new Vertex(vec(points.getAsJsonArray(id.getAsString())).add(node.pivot),
                        uv.get(0).getAsFloat(),uv.get(1).getAsFloat()));
            }
            int tex = f.get("texture").getAsInt();
            if (v.size()==4) face(node,tex,v.get(0),v.get(1),v.get(2),v.get(3));
            else for (int j=2;j<v.size();j++) // triangles and convex octagonal end caps
                face(node,tex,v.get(0),v.get(j-1),v.get(j),v.get(j));
        }
    }

    private static void cube(Node node, JsonObject e) {
        Vector3f a = vec(e.getAsJsonArray("from")), b = vec(e.getAsJsonArray("to"));
        for (var pair : e.getAsJsonObject("faces").entrySet()) {
            int[] corners = switch(pair.getKey()) {
                case "north" -> new int[]{3,1,0,2};
                case "south" -> new int[]{6,4,5,7};
                case "east" -> new int[]{7,5,1,3};
                case "west" -> new int[]{2,0,4,6};
                case "up" -> new int[]{2,6,7,3};
                case "down" -> new int[]{4,0,1,5};
                default -> throw new IllegalArgumentException();
            };
            var f = pair.getValue().getAsJsonObject();
            var uv = f.getAsJsonArray("uv");
            Vertex[] v = new Vertex[4];
            for (int i=0;i<4;i++) {
                int mask = corners[i];
                v[i] = new Vertex(new Vector3f((mask&1)==0?a.x:b.x,(mask&2)==0?a.y:b.y,(mask&4)==0?a.z:b.z),
                        uv.get(i<2?0:2).getAsFloat(),uv.get(i==0||i==3?1:3).getAsFloat());
            }
            face(node,f.get("texture").getAsInt(),v[0],v[1],v[2],v[3]);
        }
    }

    @Override
    public AABB getRenderBoundingBox(CargoHopperBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(4);
    }

    @Override
    public void render(CargoHopperBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        if (roots.isEmpty()) return;
        pose.pushPose();
        pose.translate(.5,0,.5);
        pose.mulPose(Axis.YP.rotationDegrees(switch (be.getBlockState().getValue(CargoHopperBlock.FACING)) {
            case EAST -> 90;
            case WEST -> -90;
            case NORTH -> 180;
            default -> 0;
        }));
        pose.scale(.0625f,.0625f,.0625f);
        pose.translate(-8,-2.04,-97.44);
        float time = be.driveSeconds(partial);
        for (Node root : roots) draw(root,time,pose,buffers,light,overlay);
        pose.popPose();
    }

    private void draw(Node n, float time, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        pose.pushPose();
        Vector3f o = n.pivot;
        pose.translate(o.x,o.y,o.z);
        pose.mulPose(Axis.ZP.rotationDegrees(n.rotation.z));
        pose.mulPose(Axis.YP.rotationDegrees(n.rotation.y));
        pose.mulPose(Axis.XP.rotationDegrees(n.rotation.x+n.angle(time)));
        pose.translate(-o.x,-o.y,-o.z);
        for (Face f : n.faces) {
            var out = buffers.getBuffer(RenderType.entityCutoutNoCull(textures[f.texture]));
            for (Vertex v : f.vertices) {
                out.addVertex(pose.last(),v.pos.x,v.pos.y,v.pos.z).setColor(-1)
                        .setUv(v.u/widths[f.texture],v.v/heights[f.texture])
                        .setOverlay(overlay).setLight(light).setNormal(pose.last(),f.normal.x,f.normal.y,f.normal.z);
            }
        }
        for (Node child : n.children) draw(child,time,pose,buffers,light,overlay);
        pose.popPose();
    }
}
