# Licensed HLS in Preview

Sonora can use a catalog from a provider that explicitly permits direct video playback in third-party applications. The catalog is optional and disabled until configured.

In Settings, search **Licensed HLS video catalog** and enter the provider's HTTPS JSON catalog URL. Clear it to disable the source.

A provider catalog has this structure (fictional domains and metadata shown):

```json
{
  "videos": [
    {
      "title": "Example track",
      "artist": "Example artist",
      "hlsUrl": "https://media.example.invalid/preview.m3u8",
      "ageRestricted": false,
      "startMs": 0
    }
  ]
}
```

- Both title and full artist must match the track. An optional `videoId` can identify the matching Sonora catalogue video, when known.
- The video URL must be a provider-authorized HTTPS HLS manifest. The provider must explicitly declare that the video is not age restricted. An optional `startMs` is a provider-defined starting position.
- Credentials and account cookies from other Sonora subsystems are not passed to this provider. The catalog and media must be directly accessible using approved URLs; there is no extractor or DRM workaround.
- Preview searches for Canvas first, then the matching licensed HLS video, then an available selected local video, then still artwork. The audio player remains independent and the video decoder has its audio track disabled.
- An HLS video is streamed without adding it to the Canvas disk cache. Motion and metered-network settings still apply. The separate preview audio is not guaranteed to align with a music-video starting position.
- No live provider is included or enabled by default.
