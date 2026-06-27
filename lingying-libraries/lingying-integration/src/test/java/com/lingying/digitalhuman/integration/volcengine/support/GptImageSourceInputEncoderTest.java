package com.lingying.digitalhuman.integration.volcengine.support;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class GptImageSourceInputEncoderTest {

    @Test
    void toDataUri_jpegMagic() {
        byte[] jpeg = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00};
        String dataUri = GptImageSourceInputEncoder.toDataUri(jpeg, "https://x/a.jpg");
        assertTrue(dataUri.startsWith("data:image/jpeg;base64,"));
    }

    @Test
    void toDataUri_pngByPathHint() {
        byte[] unknown = new byte[]{0x01, 0x02, 0x03};
        String dataUri = GptImageSourceInputEncoder.toDataUri(unknown, "https://x/a.png");
        assertTrue(dataUri.startsWith("data:image/png;base64,"));
    }
}
