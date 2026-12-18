package com.seedfinding.mcbiome.layer;

import com.seedfinding.mcbiome.layer.cache.IntLayerCache;
import com.seedfinding.mcbiome.layer.composite.VoronoiLayer;
import com.seedfinding.mcbiome.layer.scale.ScaleLayer;
import com.seedfinding.mccore.version.MCVersion;

public abstract class IntBiomeLayer extends BiomeLayer {

	private IntLayerCache layerCache;

	private IntLayerCache cache() {
		// Coarse layers cover a much smaller grid for the same area of the world.
		if (this.layerCache == null)
			this.layerCache = new IntLayerCache(this.scale >= 128 ? 256 : 1024);
		return this.layerCache;
	}

	public IntBiomeLayer(MCVersion version, BiomeLayer... parents) {
		super(version, parents);
	}

	public IntBiomeLayer(MCVersion version) {
		super(version);
	}

	public IntBiomeLayer(MCVersion version, long worldSeed, long salt, BiomeLayer... parents) {
		super(version, worldSeed, salt, parents);
	}

	public IntBiomeLayer(MCVersion version, long worldSeed, long salt) {
		super(version, worldSeed, salt);
	}

	public int get(int x, int y, int z) {
		return this.cache().get(x, y, z, this::sample);
	}

	public abstract int sample(int x, int y, int z);

	public void _sample(int x, int z, int xSize, int zSize) throws UnsupportedOperationException {
		if(this.getParents() == null) {
			throw new UnsupportedOperationException("Error, in our model, this should not happen (we use a null parent array)");
		}
		for(BiomeLayer biomeLayer : this.getParents()) {
			int shift = 0;
			if(this instanceof ScaleLayer) shift = 1;
			else if(this instanceof VoronoiLayer) shift = 2;
			if(biomeLayer == null) {
				for(int offX = 0; offX < xSize; offX++) {
					for(int offZ = 0; offZ < zSize; offZ++) {
						this.cache().forceStoreAndGet(x + offX, 0, z + offZ, this::sample);
					}
				}
				return;
			}

			((IntBiomeLayer)biomeLayer)._sample((x >> shift) - 1, (z >> shift) - 1, xSize + 2, zSize + 2);
			for(int offX = 0; offX < xSize; offX++) {
				for(int offZ = 0; offZ < zSize; offZ++) {
					this.get(x + offX, 0, z + offZ);
				}
			}
			return;
		}
	}

	public int[] sample(int x, int y, int z, int xSize, int ySize, int zSize) {
		int[] ids = new int[xSize * zSize];
		for(int offX = 0; offX < xSize; offX++) {
			for(int offZ = 0; offZ < zSize; offZ++) {
				ids[offX * zSize + offZ] = this.get(x + offX, 0, z + offZ);
			}
		}
		return ids;
	}

}
