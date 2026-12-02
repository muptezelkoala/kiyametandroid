package com.winlator.kiyamet;

import android.content.Context;

import com.winlator.box64.Box64Preset;
import com.winlator.container.AudioDrivers;
import com.winlator.container.Container;
import com.winlator.container.ContainerManager;
import com.winlator.container.DXWrappers;
import com.winlator.container.GraphicsDrivers;
import com.winlator.core.Callback;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * Kıyametin Öncüleri için tek, sabit Wine container'ını yönetir.
 * Genel amaçlı Winlator'daki çoklu container yapısının yerine geçer.
 */
public final class GameSetup {
    public static final String CONTAINER_NAME = "Kiyametin Onculeri";

    /**
     * Mali (Adreno olmayan) GPU'lar için başlangıç ön ayarı:
     * WineD3D (D3D9 -> OpenGL) + Gladio OpenGL sürücüsü; Vulkan tarafında Vortek.
     * Hangi ön ayarın varsayılan olacağı (d) aşamasındaki cihaz testleriyle kesinleşecek.
     */
    public static final String DEFAULT_GRAPHICS_DRIVER = GraphicsDrivers.VORTEK + "," + GraphicsDrivers.GLADIO;
    public static final String DEFAULT_DXWRAPPER = DXWrappers.WINED3D;
    public static final String DEFAULT_SCREEN_SIZE = "1280x720";

    private GameSetup() {}

    /** Mevcut oyun container'ını döndürür, yoksa null. */
    public static Container findContainer(ContainerManager manager) {
        for (Container container : manager.getContainers()) {
            if (CONTAINER_NAME.equals(container.getName())) return container;
        }
        return manager.getContainers().isEmpty() ? null : manager.getContainers().get(0);
    }

    /** Container yoksa oluşturur. Callback UI thread'inde çağrılır; hata durumunda null gelir. */
    public static void ensureContainer(Context context, Callback<Container> callback) {
        ContainerManager manager = new ContainerManager(context);
        Container existing = findContainer(manager);
        if (existing != null) {
            callback.call(existing);
            return;
        }

        try {
            JSONObject data = new JSONObject();
            data.put("name", CONTAINER_NAME);
            data.put("screenSize", DEFAULT_SCREEN_SIZE);
            data.put("envVars", Container.DEFAULT_ENV_VARS);
            data.put("graphicsDriver", DEFAULT_GRAPHICS_DRIVER);
            data.put("dxwrapper", DEFAULT_DXWRAPPER);
            data.put("audioDriver", AudioDrivers.ALSA);
            data.put("wincomponents", Container.DEFAULT_WINCOMPONENTS);
            data.put("drives", Container.DEFAULT_DRIVES);
            data.put("box64Preset", Box64Preset.DEFAULT);
            manager.createContainerAsync(data, callback);
        }
        catch (JSONException e) {
            callback.call(null);
        }
    }
}
