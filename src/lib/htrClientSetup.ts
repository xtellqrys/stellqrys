import { getRecommendedFabricLoaderVersion } from './fabric';
import { getSupportedHtrVersion, getVersionedGameDirectory } from './htrVersions';
import { installFabricLoader, listLocalVersions } from '../tauri-commands';

export interface HtrFabricProfile {
  gameDirectory: string;
  versionId: string;
  loaderVersion: string;
  installed: boolean;
}

export async function ensureHtrFabricProfile(
  baseDirectory: string,
  minecraftVersion: string,
): Promise<HtrFabricProfile> {
  const gameDirectory = getVersionedGameDirectory(baseDirectory, minecraftVersion);
  const installedProfiles = await listLocalVersions(gameDirectory);
  const compatibleProfile = installedProfiles.find((versionId) => (
    getSupportedHtrVersion(versionId)?.minecraftVersion === minecraftVersion
  ));

  if (compatibleProfile) {
    const supportedVersion = getSupportedHtrVersion(compatibleProfile);
    if (!supportedVersion) {
      throw new Error(`The installed Fabric profile for Minecraft ${minecraftVersion} is not compatible.`);
    }
    return {
      gameDirectory,
      versionId: compatibleProfile,
      loaderVersion: supportedVersion.loaderVersion,
      installed: false,
    };
  }

  const loaderVersion = await getRecommendedFabricLoaderVersion(minecraftVersion);
  const expectedVersionId = `fabric-loader-${loaderVersion}-${minecraftVersion}`;
  if (!getSupportedHtrVersion(expectedVersionId)) {
    throw new Error(
      `The recommended Fabric Loader ${loaderVersion} is not compatible with the HTR Client build for Minecraft ${minecraftVersion}.`,
    );
  }

  const versionId = await installFabricLoader(gameDirectory, minecraftVersion, loaderVersion);
  const installedVersion = getSupportedHtrVersion(versionId);
  if (!installedVersion || installedVersion.minecraftVersion !== minecraftVersion) {
    throw new Error(`Fabric installed an unexpected profile for Minecraft ${minecraftVersion}.`);
  }

  return { gameDirectory, versionId, loaderVersion: installedVersion.loaderVersion, installed: true };
}
