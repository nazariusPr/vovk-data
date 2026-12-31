package org.nazarius.VovkDataCore.api;

/** How many entities were added to the target, overwritten in it, and left alone because they existed already */
public record CopyResult(int inserted, int replaced, int skipped) {

    public CopyResult plus(CopyResult other) {
        return new CopyResult(inserted + other.inserted, replaced + other.replaced, skipped + other.skipped);
    }
}
