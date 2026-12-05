export const HTR_CLIENT_VERSIONS = [
  { minecraftVersion: '1.21.11', loaderVersion: '0.20.1', javaVersion: 21 },
] as const;

export function getHtrFabricProfileId(minecraftVersion: string): string | undefined {
  const supportedVersion = HTR_CLIENT_VERSIONS.find(
    (version) => version.minecraftVersion === minecraftVersion,
  );
  return supportedVersion
    ? `fabric-loader-${supportedVersion.loaderVersion}-${supportedVersion.minecraftVersion}`
    : undefined;
}

export function getMinecraftVersion(versionId: string): string {
  const prefix = 'fabric-loader-';
  if (!versionId.startsWith(prefix)) return versionId;
  const parts = versionId.slice(prefix.length).split('-');
  return parts.length > 1 ? parts.slice(1).join('-') : versionId;
}

export function isVersionAtLeast120(versionId: string): boolean {
  const minecraftVersion = getMinecraftVersion(versionId);
  const release = /^(\d+)\.(\d+)(?=\.|-|$)/.exec(minecraftVersion);
  if (release) {
    const major = Number(release[1]);
    const minor = Number(release[2]);
    return major > 1 || (major === 1 && minor >= 20);
  }

  const snapshot = /^(\d{2})w\d{2}[a-z]$/i.exec(minecraftVersion);
  return snapshot ? Number(snapshot[1]) >= 23 : true;
}

export function getProfileVersionId(
  profileVersionId: string | undefined,
  latestRelease: string | undefined,
  selectedVersionId: string | null,
): string | null {
  if (!profileVersionId) return selectedVersionId;
  if (profileVersionId === 'latest-release') return latestRelease || selectedVersionId;
  return profileVersionId;
}

export function getSupportedHtrVersion(versionId: string) {
  const profile = versionId.slice('fabric-loader-'.length);
  if (!versionId.startsWith('fabric-loader-')) return undefined;
  const separator = profile.lastIndexOf('-');
  if (separator < 0) return undefined;
  const minecraftVersion = profile.slice(separator + 1);
  const loaderVersion = profile.slice(0, separator);
  const supportedVersion = HTR_CLIENT_VERSIONS.find((version) => (
    version.minecraftVersion === minecraftVersion &&
    versionAtLeast(loaderVersion, version.loaderVersion)
  ));
  return supportedVersion ? { ...supportedVersion, loaderVersion } : undefined;
}

export function isUnsupportedSavedProfile(profileVersionId: string): boolean {
  const minecraftVersion = getMinecraftVersion(profileVersionId);
  return !HTR_CLIENT_VERSIONS.some((version) => version.minecraftVersion === minecraftVersion);
}

function versionAtLeast(actual: string, minimum: string): boolean {
  const parse = (version: string) => {
    const parts = version.split(/[.+-]/).slice(0, 3).map(Number);
    return parts.length === 3 && parts.every(Number.isFinite) ? parts : undefined;
  };
  const actualParts = parse(actual);
  const minimumParts = parse(minimum);
  if (!actualParts || !minimumParts) return false;
  for (let index = 0; index < 3; index += 1) {
    if (actualParts[index] !== minimumParts[index]) {
      return actualParts[index] > minimumParts[index];
    }
  }
  return true;
}

export function getVersionedGameDirectory(baseDirectory: string, minecraftVersion: string): string {
  if (!minecraftVersion || minecraftVersion === '1.21.11') return baseDirectory;
  if (!/^[A-Za-z0-9][A-Za-z0-9._+-]*$/.test(minecraftVersion)) {
    throw new Error(`Invalid Minecraft version for an instance directory: ${minecraftVersion}`);
  }
  return `${baseDirectory.replace(/[\\/]+$/, '')}/instances/${minecraftVersion}`;
}
