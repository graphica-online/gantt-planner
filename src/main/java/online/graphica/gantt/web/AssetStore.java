package online.graphica.gantt.web;

import java.util.List;

interface AssetStore {
    AssetRecord createAsset(String ownerKey, String objectPath, String mimeType, long size, String kind);
    AssetRecord findAsset(String ownerKey, long id);
    List<AssetRecord> assetsForOwner(String ownerKey);
}
