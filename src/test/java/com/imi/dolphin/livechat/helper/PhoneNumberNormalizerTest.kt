package com.imi.dolphin.livechat.helper

import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneNumberNormalizerTest {
    @Test fun `nomor lokal 08 jadi 62`() = assertEquals("6280979869863", PhoneNumberNormalizer.normalize("080979869863"))
    @Test fun `sudah 62 tidak berubah`() = assertEquals("628223322333", PhoneNumberNormalizer.normalize("628223322333"))
    @Test fun `plus 62 kehilangan plus`() = assertEquals("628223322333", PhoneNumberNormalizer.normalize("+628223322333"))
    @Test fun `spasi strip dan kurung dibuang`() = assertEquals("628123456789", PhoneNumberNormalizer.normalize(" 0812-3456 (789) "))
    @Test fun `kode negara lain dibiarkan`() = assertEquals("+6591234567", PhoneNumberNormalizer.normalize("+6591234567"))
    @Test fun `kosong tetap kosong`() = assertEquals("", PhoneNumberNormalizer.normalize("  "))
}
