interface FabricLoaderCandidate {
  loader: {
    version: string;
    stable: boolean;
  };
}

function isFabricLoaderCandidate(value: unknown): value is FabricLoaderCandidate {
  if (typeof value !== 'object' || value === null || !('loader' in value)) return false;
  const loader = value.loader;
  return typeof loader === 'object'
    && loader !== null
    && 'version' in loader
    && typeof loader.version === 'string'
    && loader.version.length > 0
    && 'stable' in loader
    && typeof loader.stable === 'boolean';
}

export async function getRecommendedFabricLoaderVersion(minecraftVersion: string): Promise<string> {
  const response = await fetch(
    `https://meta.fabricmc.net/v2/versions/loader/${encodeURIComponent(minecraftVersion)}`,
  );
  if (!response.ok) {
    throw new Error(`Fabric metadata request failed (${response.status}).`);
  }

  const payload: unknown = await response.json();
  if (!Array.isArray(payload)) {
    throw new Error(`Fabric returned invalid loader metadata for Minecraft ${minecraftVersion}.`);
  }

  const candidates = payload.filter(isFabricLoaderCandidate);
  const recommended = candidates.find((candidate) => candidate.loader.stable);
  if (!recommended) {
    throw new Error(`Fabric does not provide a stable loader for Minecraft ${minecraftVersion}.`);
  }
  return recommended.loader.version;
}
