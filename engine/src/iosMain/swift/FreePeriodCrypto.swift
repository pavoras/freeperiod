import CryptoKit
import Foundation

@objc(FPBackupCrypto)
public final class FreePeriodCrypto: NSObject {
    @objc(sealWithKey:nonce:aad:plaintext:)
    public static func seal(key: Data, nonce: Data, aad: Data, plaintext: Data) -> Data? {
        do {
            let box = try AES.GCM.seal(
                plaintext,
                using: SymmetricKey(data: key),
                nonce: AES.GCM.Nonce(data: nonce),
                authenticating: aad
            )
            return box.ciphertext + box.tag
        } catch {
            return nil
        }
    }

    @objc(openWithKey:nonce:aad:ciphertextAndTag:)
    public static func open(key: Data, nonce: Data, aad: Data, ciphertextAndTag: Data) -> Data? {
        let tagBytes = 16
        guard ciphertextAndTag.count >= tagBytes else { return nil }
        do {
            let box = try AES.GCM.SealedBox(
                nonce: AES.GCM.Nonce(data: nonce),
                ciphertext: ciphertextAndTag.dropLast(tagBytes),
                tag: ciphertextAndTag.suffix(tagBytes)
            )
            return try AES.GCM.open(box, using: SymmetricKey(data: key), authenticating: aad)
        } catch {
            return nil
        }
    }
}
