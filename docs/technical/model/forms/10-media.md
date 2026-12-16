<!--
  Copyright 2026 The Collect One Authors.

  Licensed under the Apache License, Version 2.0 (the "License");
  you may not use this file except in compliance with the License.
  You may obtain a copy of the License at

      https://www.apache.org/licenses/LICENSE-2.0

  Unless required by applicable law or agreed to in writing, software
  distributed under the License is distributed on an "AS IS" BASIS,
  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
  See the License for the specific language governing permissions and
  limitations under the License.
-->

# Media

> **Note:** Some features described in this document are not in the current build; they are held out and tracked in #2768.


ProtoForms provides first-class support for multi-media attachments in labels,
hints, and select choices. Instead of ad-hoc `<value form="...">` tags, media
resources are represented as strongly typed `MediaRef` messages.

## `MediaRef` Message Definition

```protobuf
message MediaRef {
  // Standard thumbnail/display image URI (JPEG, PNG, GIF, SVG, WebP).
  string image_uri = 1;

  // High-resolution image URI for pan-and-zoom modal views.
  string big_image_uri = 2;

  // Audio prompt or question readout URI (MP3, AAC, OGG, WAV).
  string audio_uri = 3;

  // Video guidance or demonstration URI (MP4, WebM).
  string video_uri = 4;
}
```

Media references live on `LocalizedString.media` inside `TranslationCatalog`
(`LabelDef` has no direct `media` field). View controls, groups, repeats, and
inline `ControlDef.choices` attach media by referencing a translation entry via
`LabelDef.text_id`.

For self-contained user-authored choice images in the Form editor (without
separate asset files), Collect One encodes choice images either as inline
`data:<mimeType>;base64,...` URIs in a choice secondary instance's
`collectone_image` column or via `jr:itext(...)` entries in
`TranslationCatalog`.

## Localized Media in `TranslationCatalog`

```textproto
model {
  translations {
    languages {
      language: "English"
      is_default: true
      strings {
        key: "bird_call_prompt"
        value {
          value: "Listen to the recorded red-tailed hawk call:"
          media {
            image_uri: "jr://images/redtailed_hawk_thumb.jpg"
            big_image_uri: "jr://images/redtailed_hawk_full.jpg"
            audio_uri: "jr://audio/redtailed_hawk.mp3"
          }
        }
      }
    }
  }
}
```

## Direct Media on View Controls and Options

Because `LabelDef` does not carry a `media` field directly, inline options on
`ControlDef.choices` reference media through `label.text_id` backed by
`ModelDef.translations`:

```textproto
model {
  translations {
    languages {
      language: "English"
      is_default: true
      strings {
        key: "species_golden_eagle"
        value {
          value: "Golden Eagle"
          media {
            image_uri: "jr://images/golden_eagle.jpg"
            big_image_uri: "jr://images/golden_eagle_hi_res.jpg"
          }
        }
      }
    }
  }
}

view {
  components {
    control {
      field_ref: "selected_species"
      type: CONTROL_TYPE_SELECT_ONE
      label {
        text: "Select the observed bird:"
      }
      choices {
        value: "golden_eagle"
        label {
          text_id: "species_golden_eagle"
          text: "Golden Eagle"
        }
      }
    }
  }
}
```

## Interactive Image Behavior

-   When both `image_uri` and `big_image_uri` are specified, clients are
    expected to render the standard image with an interactive zoom indicator so
    tapping opens a fullscreen pannable and zoomable viewer.
-   When only `image_uri` is supplied, the image is rendered inline without
    modal zoom.
-   `big_image_uri` should not be provided without `image_uri`.

> **Implementation note:** In the current Compose UI, choice `image_uri` icons
> and inline `data:` choice images decode and render inline, while question
> label media as well as choice `big_image_uri`, `audio_uri`, and `video_uri`
> attachments currently render as URI badges rather than interactive fullscreen
> zoom modals or audio/video players.

## Minimum Client Format Support

Implementations must support the following standard media formats:

-   **Images**: JPEG, PNG, GIF, SVG, WebP
-   **Audio**: MP3, AAC, OGG, WAV
-   **Video**: MP4, WebM
