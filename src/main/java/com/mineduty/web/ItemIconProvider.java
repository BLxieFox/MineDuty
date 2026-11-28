package com.mineduty.web;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.loading.FMLEnvironment;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class ItemIconProvider {
    private final MinecraftServer server;
    private final ResourceManager serverResources;
    private final Map<String, byte[]> cache = new ConcurrentHashMap<>();

    public ItemIconProvider(MinecraftServer server) {
        this.server = server;
        this.serverResources = server.getResourceManager();
    }

    public byte[] icon(String itemId) {
        return cache.computeIfAbsent(itemId, this::loadIcon);
    }

    private byte[] loadIcon(String itemId) {
        ResourceLocation id = ResourceLocation.tryParse(itemId);
        if (id == null) {
            return fallback(itemId);
        }
        try {
            List<ResourceLocation> textures = resolveTextures(id);
            if (!textures.isEmpty()) {
                BufferedImage composed = compose(textures);
                if (composed != null) {
                    return toPng(scale(composed, 32, 32));
                }
            }
        } catch (RuntimeException ignored) {
            // Mods can use custom renderers without a conventional item model.
        }
        return fallback(itemId);
    }

    private List<ResourceLocation> resolveTextures(ResourceLocation itemId) {
        ResourceLocation modelId = new ResourceLocation(itemId.getNamespace(),
                "item/" + itemId.getPath());
        JsonObject model = readModel(modelId, new HashSet<>());
        if (model == null) {
            return List.of(new ResourceLocation(itemId.getNamespace(), "item/" + itemId.getPath()));
        }

        List<ResourceLocation> result = new ArrayList<>();
        JsonObject textures = model.has("textures") && model.get("textures").isJsonObject()
                ? model.getAsJsonObject("textures") : new JsonObject();
        Set<String> keys = new java.util.LinkedHashSet<>();
        if (textures.has("layer0")) {
            keys.add("layer0");
        }
        if (textures.has("layer1")) {
            keys.add("layer1");
        }
        for (String key : textures.keySet()) {
            if (key.startsWith("layer")) {
                keys.add(key);
            }
        }
        if (keys.isEmpty()) {
            if (textures.has("all")) {
                keys.add("all");
            } else {
                keys.add("particle");
            }
        }
        for (String key : keys) {
            String texture = resolveTextureReference(textures, textures.get(key), 0);
            ResourceLocation location = textureLocation(texture);
            if (location != null) {
                result.add(location);
            }
        }
        if (result.isEmpty()) {
            result.add(new ResourceLocation(itemId.getNamespace(), "item/" + itemId.getPath()));
        }
        return result;
    }

    private JsonObject readModel(ResourceLocation modelId, Set<ResourceLocation> visited) {
        if (!visited.add(modelId) || visited.size() > 12) {
            return null;
        }
        ResourceLocation file = new ResourceLocation(modelId.getNamespace(),
                "models/" + modelId.getPath() + ".json");
        try {
            Resource resource = resources().getResource(file).orElse(null);
            if (resource == null) {
                return null;
            }
            try (InputStream stream = resource.open()) {
                JsonElement element = JsonParser.parseReader(new InputStreamReader(stream,
                        StandardCharsets.UTF_8));
                if (!element.isJsonObject()) {
                    return null;
                }
                JsonObject own = element.getAsJsonObject();
                if (own.has("parent") && own.get("parent").isJsonPrimitive()) {
                    ResourceLocation parent = ResourceLocation.tryParse(
                            own.get("parent").getAsString());
                    if (parent != null) {
                        JsonObject inherited = readModel(parent, visited);
                        if (inherited != null) {
                            JsonObject merged = inherited.deepCopy();
                            JsonObject ownTextures = own.has("textures")
                                    ? own.getAsJsonObject("textures") : new JsonObject();
                            JsonObject mergedTextures = merged.has("textures")
                                    ? merged.getAsJsonObject("textures") : new JsonObject();
                            for (String key : ownTextures.keySet()) {
                                mergedTextures.add(key, ownTextures.get(key));
                            }
                            merged.add("textures", mergedTextures);
                            return merged;
                        }
                    }
                }
                return own;
            }
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }

    private String resolveTextureReference(JsonObject textures, JsonElement value, int depth) {
        if (value == null || depth > 8) {
            return null;
        }
        String text = value.getAsString();
        if (text.startsWith("#")) {
            JsonElement next = textures.get(text.substring(1));
            if (next == null) {
                return null;
            }
            return resolveTextureReference(textures, next, depth + 1);
        }
        return text;
    }

    private ResourceLocation textureLocation(String texture) {
        if (texture == null || texture.isBlank()) {
            return null;
        }
        ResourceLocation parsed = ResourceLocation.tryParse(texture);
        if (parsed == null) {
            return null;
        }
        return new ResourceLocation(parsed.getNamespace(),
                "textures/" + parsed.getPath() + ".png");
    }

    private BufferedImage compose(List<ResourceLocation> textures) {
        BufferedImage result = null;
        for (ResourceLocation texture : textures) {
            BufferedImage image = readTexture(texture);
            if (image == null) {
                continue;
            }
            if (result == null) {
                result = new BufferedImage(image.getWidth(), image.getHeight(),
                        BufferedImage.TYPE_INT_ARGB);
            }
            Graphics2D graphics = result.createGraphics();
            graphics.drawImage(image, 0, 0, null);
            graphics.dispose();
        }
        return result;
    }

    private BufferedImage readTexture(ResourceLocation location) {
        try {
            Resource resource = resources().getResource(location).orElse(null);
            if (resource == null) {
                return null;
            }
            try (InputStream stream = resource.open()) {
                BufferedImage source = ImageIO.read(stream);
                if (source == null) {
                    return null;
                }
                if (source.getHeight() > source.getWidth()
                        && source.getHeight() % source.getWidth() == 0) {
                    return source.getSubimage(0, 0, source.getWidth(), source.getWidth());
                }
                return source;
            }
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }

    private BufferedImage scale(BufferedImage source, int width, int height) {
        BufferedImage scaled = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = scaled.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        double factor = Math.min((double) width / source.getWidth(),
                (double) height / source.getHeight());
        int drawWidth = Math.max(1, (int) Math.round(source.getWidth() * factor));
        int drawHeight = Math.max(1, (int) Math.round(source.getHeight() * factor));
        graphics.drawImage(source, (width - drawWidth) / 2, (height - drawHeight) / 2,
                drawWidth, drawHeight, null);
        graphics.dispose();
        return scaled;
    }

    private byte[] fallback(String itemId) {
        BufferedImage image = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_OFF);
        int hash = itemId.hashCode();
        Color base = Color.getHSBColor((hash & 0xFFFF) / 65535.0F, 0.45F, 0.75F);
        graphics.setColor(new Color(base.getRed(), base.getGreen(), base.getBlue(), 235));
        graphics.fillRect(5, 5, 22, 22);
        graphics.setColor(new Color(255, 255, 255, 110));
        graphics.fillRect(7, 7, 18, 3);
        graphics.fillRect(7, 7, 3, 18);
        graphics.setColor(new Color(0, 0, 0, 110));
        graphics.fillRect(5, 24, 22, 3);
        graphics.fillRect(24, 5, 3, 22);
        graphics.dispose();
        return toPng(image);
    }

    private static byte[] toPng(BufferedImage image) {
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            ImageIO.write(image, "png", output);
            return output.toByteArray();
        } catch (IOException exception) {
            return new byte[0];
        }
    }

    private ResourceManager resources() {
        if (FMLEnvironment.dist.isClient()) {
            ResourceManager clientResources = DistExecutor.unsafeCallWhenOn(Dist.CLIENT,
                    () -> com.mineduty.client.ClientResourceAccess::resourceManager);
            if (clientResources != null) {
                return clientResources;
            }
        }
        return serverResources;
    }
}
