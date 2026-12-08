// Copyright 2026 The Collect One Authors.
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//     https://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.

import AppMobile
import CoreLocation
import Foundation
import MapboxMaps

/// Swift implementation of Kotlin's `IosOfflineRegionBridge` backed by the Mapbox Maps SDK for iOS
/// (`OfflineManager` and the default `TileStore`, shared with `AppMapboxView`).
///
/// Available only when `MBXAccessToken` is configured in `Info.plist` (matching
/// `AppMapboxViewFactory`). Without a token, `defaultOfflineRegionClient` falls back to
/// `UnavailableOfflineRegionClient`.
final class IosMapboxOfflineRegionBridge: NSObject, IosOfflineRegionBridge {
  private lazy var offlineManager = OfflineManager()
  private lazy var tileStore = TileStore.default

  var isAvailable: Bool {
    let token = Bundle.main.object(forInfoDictionaryKey: "MBXAccessToken") as? String ?? ""
    return !token.isEmpty && !token.hasPrefix("$(")
  }

  func estimate(
    spec: IosOfflineRegionSpec,
    onComplete: @escaping (IosOfflineRegionEstimate?, String?, String?) -> Void
  ) -> any IosOfflineRegionCancelable {
    guard let loadOptions = makeLoadOptions(spec: spec) else {
      onComplete(
        nil,
        MapboxOfflineMapping.shared.ERROR_TILESET_DESCRIPTOR,
        "Invalid offline map style or bounds"
      )
      return NoOpCancelable()
    }

    let cancelable = tileStore.estimateTileRegion(
      forId: spec.regionId,
      loadOptions: loadOptions,
      estimateOptions: nil,
      progress: { _ in }
    ) { result in
      switch result {
      case .success(let estimate):
        onComplete(
          IosOfflineRegionEstimate(
            storageBytes: Int64(clamping: estimate.storageSize),
            transferBytes: Int64(clamping: estimate.transferSize),
            errorMargin: estimate.errorMargin
          ),
          nil,
          nil
        )
      case .failure(let error):
        let (code, message) = Self.describe(error: error)
        onComplete(nil, code, message)
      }
    }
    return MapboxCancelableWrapper(cancelable)
  }

  func download(
    spec: IosOfflineRegionSpec,
    onProgress: @escaping (IosOfflineRegionProgress) -> Void,
    onComplete: @escaping (String?, String?) -> Void
  ) -> any IosOfflineRegionCancelable {
    guard let loadOptions = makeLoadOptions(spec: spec) else {
      onComplete(
        MapboxOfflineMapping.shared.ERROR_TILESET_DESCRIPTOR,
        "Invalid offline map style or bounds"
      )
      return NoOpCancelable()
    }

    let cancelable = tileStore.loadTileRegion(
      forId: spec.regionId,
      loadOptions: loadOptions,
      progress: { progress in
        onProgress(
          IosOfflineRegionProgress(
            completed: Int64(clamping: progress.completedResourceCount),
            required: Int64(clamping: progress.requiredResourceCount),
            completedBytes: Int64(clamping: progress.completedResourceSize)
          )
        )
      }
    ) { result in
      switch result {
      case .success:
        onComplete(nil, nil)
      case .failure(let error):
        let (code, message) = Self.describe(error: error)
        onComplete(code, message)
      }
    }
    return MapboxCancelableWrapper(cancelable)
  }

  func regionIds(onComplete: @escaping ([String]?, String?, String?) -> Void) {
    tileStore.allTileRegions { result in
      switch result {
      case .success(let regions):
        onComplete(regions.map(\.id), nil, nil)
      case .failure(let error):
        let (code, message) = Self.describe(error: error)
        onComplete(nil, code, message)
      }
    }
  }

  func remove(regionId: String, onComplete: @escaping (String?, String?) -> Void) {
    tileStore.removeRegion(forId: regionId) { result in
      switch result {
      case .success:
        onComplete(nil, nil)
      case .failure(let error):
        let (code, message) = Self.describe(error: error)
        onComplete(code, message)
      }
    }
  }

  private func makeLoadOptions(spec: IosOfflineRegionSpec) -> TileRegionLoadOptions? {
    guard let uri = StyleURI(rawValue: spec.styleUri) else { return nil }
    let minZ = UInt8(clamping: spec.minZoom)
    let maxZ = max(minZ, UInt8(clamping: spec.maxZoom))
    let stylePackOptions = StylePackLoadOptions(
      glyphsRasterizationMode: .ideographsRasterizedLocally,
      acceptExpired: true
    )
    let descriptorOptions = TilesetDescriptorOptions(
      styleURI: uri,
      zoomRange: minZ...maxZ,
      tilesets: nil,
      stylePackOptions: stylePackOptions
    )
    let descriptor = offlineManager.createTilesetDescriptor(for: descriptorOptions)
    let ring = [
      CLLocationCoordinate2D(latitude: spec.south, longitude: spec.west),
      CLLocationCoordinate2D(latitude: spec.south, longitude: spec.east),
      CLLocationCoordinate2D(latitude: spec.north, longitude: spec.east),
      CLLocationCoordinate2D(latitude: spec.north, longitude: spec.west),
      CLLocationCoordinate2D(latitude: spec.south, longitude: spec.west),
    ]
    return TileRegionLoadOptions(
      geometry: .polygon(Polygon([ring])),
      descriptors: [descriptor],
      acceptExpired: true,
      networkRestriction: .none
    )
  }

  private static func describe(error: Error) -> (String, String) {
    let code: String
    if let tileError = error as? TileRegionError {
      switch tileError {
      case .canceled:
        code = MapboxOfflineMapping.shared.ERROR_CANCELED
      case .doesNotExist:
        code = MapboxOfflineMapping.shared.ERROR_DOES_NOT_EXIST
      case .tilesetDescriptor:
        code = MapboxOfflineMapping.shared.ERROR_TILESET_DESCRIPTOR
      case .diskFull:
        code = MapboxOfflineMapping.shared.ERROR_DISK_FULL
      case .tileCountExceeded:
        code = MapboxOfflineMapping.shared.ERROR_TILE_COUNT_EXCEEDED
      case .other:
        code = MapboxOfflineMapping.shared.ERROR_OTHER
      @unknown default:
        code = MapboxOfflineMapping.shared.ERROR_OTHER
      }
    } else {
      code = MapboxOfflineMapping.shared.ERROR_OTHER
    }
    return (code, error.localizedDescription)
  }
}

private final class MapboxCancelableWrapper: NSObject, IosOfflineRegionCancelable {
  private let cancelable: Cancelable

  init(_ cancelable: Cancelable) {
    self.cancelable = cancelable
  }

  func cancel() {
    cancelable.cancel()
  }
}

private final class NoOpCancelable: NSObject, IosOfflineRegionCancelable {
  func cancel() {}
}
