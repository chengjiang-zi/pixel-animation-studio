extends SceneTree

# Godot 4 CLI bridge for a trusted Pixel Studio frame archive.
func _initialize() -> void:
    var args := OS.get_cmdline_user_args()
    if args.size() != 2 or not args[1].ends_with(".res") or FileAccess.file_exists(args[1]):
        push_error("Require an input frame ZIP and a new .res destination")
        quit(2)
        return
    var archive := ZIPReader.new()
    if archive.open(args[0]) != OK:
        quit(3)
        return
    var manifest = JSON.parse_string(archive.read_file("animation.json").get_string_from_utf8())
    if not manifest is Dictionary or not manifest.get("frames") is Array:
        quit(4)
        return
    var frames: Array = manifest.frames
    if frames.is_empty() or frames.size() > 256:
        quit(5)
        return
    var resource := SpriteFrames.new()
    resource.set_animation_speed("default", 1000)
    PortableCompressedTexture2D.set_keep_all_compressed_buffers(true)
    var encoded := []
    var total := 0
    for i in frames.size():
        var row = frames[i]
        var path := "frames/%03d.png" % i
        if not row is Dictionary or row.get("file") != path:
            quit(6)
            return
        var ms := int(row.get("duration_ms", 0))
        var image := Image.new()
        if ms < 1 or ms > 60000 or image.load_png_from_buffer(archive.read_file(path)) != OK:
            quit(7)
            return
        if image.get_width() != manifest.get("width") or image.get_height() != manifest.get("height"):
            quit(8)
            return
        image.convert(Image.FORMAT_RGBA8)
        var texture := PortableCompressedTexture2D.new()
        texture.create_from_image(image, PortableCompressedTexture2D.COMPRESSION_MODE_LOSSLESS)
        encoded.append(texture.get("_data"))
        resource.add_frame("default", texture, ms)
        total += ms
    archive.close()
    if ResourceSaver.save(resource, args[1]) != OK:
        quit(9)
        return
    var loaded := ResourceLoader.load(args[1], "SpriteFrames", ResourceLoader.CACHE_MODE_IGNORE) as SpriteFrames
    if loaded == null or loaded.get_frame_count("default") != frames.size():
        quit(10)
        return
    var sprite := AnimatedSprite2D.new()
    sprite.sprite_frames = loaded
    sprite.play("default")
    for i in frames.size():
        sprite.frame = i
        var duration := loaded.get_frame_duration("default", i) / loaded.get_animation_speed("default")
        var texture := loaded.get_frame_texture("default", i) as PortableCompressedTexture2D
        if sprite.frame != i or not is_equal_approx(duration * 1000, float(frames[i].duration_ms)) or texture == null:
            sprite.free()
            quit(11)
            return
        # The headless renderer cannot read GPU pixels. Match each stored lossless payload.
        if encoded[i].is_empty() or texture.get("_data") != encoded[i]:
            sprite.free()
            quit(12)
            return
    sprite.free()
    print("PASS Godot SpriteFrames reload: %d frames / %d ms / lossless payloads matched" % [frames.size(), total])
    quit(0)
