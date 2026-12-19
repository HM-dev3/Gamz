use aes_gcm::aead::{Aead, KeyInit};
use aes_gcm::{Aes128Gcm, Nonce};
use curve25519_dalek::constants::ED25519_BASEPOINT_POINT;
use curve25519_dalek::edwards::{CompressedEdwardsY, EdwardsPoint};
use curve25519_dalek::scalar::Scalar;
use curve25519_dalek::traits::IsIdentity;
use hkdf::Hkdf;
use rand::rngs::OsRng;
use rand::RngCore;
use sha2::{Digest, Sha256, Sha512};
use std::sync::Mutex;

const SPAKE2_M: [u8; 32] = [
    0x5a, 0xda, 0x7e, 0x4b, 0xf6, 0xdd, 0xd9, 0xad, 0xb6, 0x62, 0x6d, 0x32, 0x13, 0x1c, 0x6b, 0x5c,
    0x51, 0xa1, 0xe3, 0x47, 0xa3, 0x47, 0x8f, 0x53, 0xcf, 0xcf, 0x44, 0x1b, 0x88, 0xee, 0xd1, 0x2e,
];
const SPAKE2_N: [u8; 32] = [
    0x10, 0xe3, 0xdf, 0x0a, 0xe3, 0x7d, 0x8e, 0x7a, 0x99, 0xb5, 0xfe, 0x74, 0xb4, 0x46, 0x72, 0x10,
    0x3d, 0xbd, 0xdc, 0xbd, 0x06, 0xaf, 0x68, 0x0d, 0x71, 0x32, 0x9a, 0x11, 0x69, 0x3b, 0xc7, 0x78,
];
const CLIENT_NAME: &[u8] = b"adb pair client\0";
const SERVER_NAME: &[u8] = b"adb pair server\0";
const HKDF_INFO: &[u8] = b"adb pairing_auth aes-128-gcm key";
const PEER_INFO_SIZE: usize = 8192;
const AES_TAG_SIZE: usize = 16;
const RSA_PUBLIC_KEY_TYPE: u8 = 0x00;

struct ClientHandshake {
    password_scalar: Scalar,
    ephemeral_scalar: Scalar,
    message: Vec<u8>,
    password_hash: [u8; 64],
}

struct PairingSession {
    handshake: Option<ClientHandshake>,
    key: Option<[u8; 16]>,
}

static SESSION: Mutex<Option<PairingSession>> = Mutex::new(None);

fn lock_session() -> std::sync::MutexGuard<'static, Option<PairingSession>> {
    SESSION.lock().unwrap_or_else(|poisoned| poisoned.into_inner())
}

fn mask_points() -> Option<(EdwardsPoint, EdwardsPoint)> {
    let mask_m = CompressedEdwardsY(SPAKE2_M).decompress()?;
    let mask_n = CompressedEdwardsY(SPAKE2_N).decompress()?;
    Some((mask_m, mask_n))
}

fn password_material(pairing_code: &[u8], exported_keying_material: &[u8]) -> Option<(Scalar, [u8; 64])> {
    if pairing_code.is_empty() || exported_keying_material.is_empty() {
        return None;
    }
    let mut password = Vec::with_capacity(pairing_code.len() + exported_keying_material.len());
    password.extend_from_slice(pairing_code);
    password.extend_from_slice(exported_keying_material);
    let digest = Sha512::digest(&password);
    let mut password_hash = [0u8; 64];
    password_hash.copy_from_slice(&digest);
    let password_scalar = Scalar::from_bytes_mod_order_wide(&password_hash);
    Some((password_scalar, password_hash))
}

fn random_ephemeral_scalar() -> Scalar {
    loop {
        let mut random = [0u8; 32];
        let mut rng = OsRng;
        rng.fill_bytes(&mut random);
        random[31] &= 0x01;
        let scalar = Scalar::from_bytes_mod_order(random);
        if scalar != Scalar::ZERO {
            return scalar * Scalar::from(8u64);
        }
    }
}

fn client_message(password_scalar: Scalar, ephemeral_scalar: Scalar) -> Option<Vec<u8>> {
    let (mask_m, _) = mask_points()?;
    let public = mask_m * password_scalar + ED25519_BASEPOINT_POINT * ephemeral_scalar;
    Some(public.compress().to_bytes().to_vec())
}

fn update_length_prefixed(hasher: &mut Sha512, data: &[u8]) {
    hasher.update((data.len() as u64).to_le_bytes());
    hasher.update(data);
}

fn transcript_key(
    client_message: &[u8],
    server_message: &[u8],
    shared_point: &[u8],
    password_hash: &[u8; 64]
) -> [u8; 64] {
    let mut hasher = Sha512::new();
    update_length_prefixed(&mut hasher, CLIENT_NAME);
    update_length_prefixed(&mut hasher, SERVER_NAME);
    update_length_prefixed(&mut hasher, client_message);
    update_length_prefixed(&mut hasher, server_message);
    update_length_prefixed(&mut hasher, shared_point);
    update_length_prefixed(&mut hasher, password_hash);
    let digest = hasher.finalize();
    let mut result = [0u8; 64];
    result.copy_from_slice(&digest);
    result
}

fn derive_key(key_material: &[u8]) -> Option<[u8; 16]> {
    let hkdf = Hkdf::<Sha256>::new(None, key_material);
    let mut key = [0u8; 16];
    hkdf.expand(HKDF_INFO, &mut key).ok()?;
    Some(key)
}

fn nonce_for(sequence: u32) -> [u8; 12] {
    let mut nonce = [0u8; 12];
    nonce[..4].copy_from_slice(&sequence.to_le_bytes());
    nonce
}

fn encrypt_packet(key: &[u8; 16], sequence: u32, plaintext: &[u8]) -> Option<Vec<u8>> {
    let cipher = Aes128Gcm::new_from_slice(key).ok()?;
    let nonce_bytes = nonce_for(sequence);
    let nonce = Nonce::from_slice(&nonce_bytes);
    cipher.encrypt(nonce, plaintext).ok()
}

fn decrypt_packet(key: &[u8; 16], sequence: u32, ciphertext: &[u8]) -> Option<Vec<u8>> {
    let cipher = Aes128Gcm::new_from_slice(key).ok()?;
    let nonce_bytes = nonce_for(sequence);
    let nonce = Nonce::from_slice(&nonce_bytes);
    cipher.decrypt(nonce, ciphertext).ok()
}

pub fn create_client_message(pairing_code: &[u8], exported_keying_material: &[u8]) -> Option<Vec<u8>> {
    let (password_scalar, password_hash) =
        password_material(pairing_code, exported_keying_material)?;
    let ephemeral_scalar = random_ephemeral_scalar();
    let message = client_message(password_scalar, ephemeral_scalar)?;
    let mut guard = lock_session();
    *guard = Some(PairingSession {
        handshake: Some(ClientHandshake {
            password_scalar,
            ephemeral_scalar,
            message: message.clone(),
            password_hash,
        }),
        key: None,
    });
    Some(message)
}

pub fn finalize_and_encrypt_detailed(
    server_message: &[u8],
    rsa_public_key_payload: &[u8]
) -> Result<Vec<u8>, &'static str> {
    if rsa_public_key_payload.is_empty() || rsa_public_key_payload.len() > PEER_INFO_SIZE - 1 {
        return Err("rsa_payload_invalid");
    }
    let session = lock_session().take().ok_or("no_session")?;
    let handshake = session.handshake.ok_or("no_handshake")?;
    if server_message.len() != 32 {
        return Err("server_message_len");
    }
    let mut server_bytes = [0u8; 32];
    server_bytes.copy_from_slice(server_message);
    let server_point = CompressedEdwardsY(server_bytes)
        .decompress()
        .ok_or("server_point_invalid")?;
    let (_, mask_n) = mask_points().ok_or("mask_invalid")?;
    let shared = (server_point - mask_n * handshake.password_scalar) * handshake.ephemeral_scalar;
    if shared.is_identity() {
        return Err("shared_identity");
    }
    let shared_bytes = shared.compress().to_bytes();
    let transcript = transcript_key(
        &handshake.message,
        server_message,
        &shared_bytes,
        &handshake.password_hash
    );
    let key = derive_key(&transcript).ok_or("transcript_key")?;

    let mut peer_info = [0u8; PEER_INFO_SIZE];
    peer_info[0] = RSA_PUBLIC_KEY_TYPE;
    peer_info[1..1 + rsa_public_key_payload.len()].copy_from_slice(rsa_public_key_payload);
    let encrypted = encrypt_packet(&key, 0, &peer_info).ok_or("encrypt_failed")?;

    let mut guard = lock_session();
    *guard = Some(PairingSession {
        handshake: None,
        key: Some(key),
    });
    Ok(encrypted)
}

pub fn decrypt_peer_info(encrypted_peer_info: &[u8]) -> Option<Vec<u8>> {
    if encrypted_peer_info.len() != PEER_INFO_SIZE + AES_TAG_SIZE {
        return None;
    }
    let session = lock_session().take()?;
    let key = session.key?;
    let plaintext = decrypt_packet(&key, 0, encrypted_peer_info)
        .or_else(|| decrypt_packet(&key, 1, encrypted_peer_info))?;
    if plaintext.len() != PEER_INFO_SIZE {
        return None;
    }
    Some(plaintext)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn deterministic_scalar(mut seed: [u8; 32]) -> Scalar {
        seed[31] &= 0x01;
        Scalar::from_bytes_mod_order(seed) * Scalar::from(8u64)
    }

    fn server_message(
        password_scalar: Scalar,
        ephemeral_scalar: Scalar,
        mask_n: EdwardsPoint
    ) -> (Vec<u8>, EdwardsPoint) {
        let public = mask_n * password_scalar + ED25519_BASEPOINT_POINT * ephemeral_scalar;
        (public.compress().to_bytes().to_vec(), public)
    }

    #[test]
    fn boring_ssl_alice_bob_round_trip() {
        let pairing_code = b"123456";
        let exporter = [0x33u8; 64];
        let (password_scalar, password_hash) =
            password_material(pairing_code, &exporter).unwrap();
        let (mask_m, mask_n) = mask_points().unwrap();

        let alice_ephemeral = deterministic_scalar([0x11u8; 32]);
        let bob_ephemeral = deterministic_scalar([0x22u8; 32]);
        let alice_point = mask_m * password_scalar
            + ED25519_BASEPOINT_POINT * alice_ephemeral;
        let (bob_message, bob_point) =
            server_message(password_scalar, bob_ephemeral, mask_n);
        let alice_message = alice_point.compress().to_bytes().to_vec();

        let alice_shared =
            (bob_point - mask_n * password_scalar) * alice_ephemeral;
        let bob_shared =
            (alice_point - mask_m * password_scalar) * bob_ephemeral;

        assert!(!alice_shared.is_identity());
        assert_eq!(alice_shared, bob_shared);

        let shared_bytes = alice_shared.compress().to_bytes();
        let alice_transcript = transcript_key(
            &alice_message,
            &bob_message,
            &shared_bytes,
            &password_hash
        );
        let bob_transcript = transcript_key(
            &alice_message,
            &bob_message,
            &shared_bytes,
            &password_hash
        );
        assert_eq!(alice_transcript, bob_transcript);

        let alice_key = derive_key(&alice_transcript).unwrap();
        let bob_key = derive_key(&bob_transcript).unwrap();
        assert_eq!(alice_key, bob_key);

        let peer_info = [0x5au8; PEER_INFO_SIZE];
        let encrypted = encrypt_packet(&alice_key, 0, &peer_info).unwrap();
        let decrypted = decrypt_packet(&bob_key, 0, &encrypted).unwrap();
        assert_eq!(decrypted, peer_info);

        let server_response = encrypt_packet(&bob_key, 1, &peer_info).unwrap();
        let decrypted_response = decrypt_packet(&alice_key, 1, &server_response).unwrap();
        assert_eq!(decrypted_response, peer_info);
    }

    #[test]
    fn jni_session_round_trip() {
        let pairing_code = b"654321";
        let exporter = [0x44u8; 64];
        let alice_message = create_client_message(pairing_code, &exporter).unwrap();
        assert_eq!(alice_message.len(), 32);

        let (password_scalar, password_hash) =
            password_material(pairing_code, &exporter).unwrap();
        let bob_ephemeral = deterministic_scalar([0x55u8; 32]);
        let (mask_m, mask_n) = mask_points().unwrap();
        let (bob_message, _bob_point) =
            server_message(password_scalar, bob_ephemeral, mask_n);

        let mut alice_point_bytes = [0u8; 32];
        alice_point_bytes.copy_from_slice(&alice_message);
        let alice_point = CompressedEdwardsY(alice_point_bytes).decompress().unwrap();
        let bob_shared =
            (alice_point - mask_m * password_scalar) * bob_ephemeral;
        assert!(!bob_shared.is_identity());

        let shared_bytes = bob_shared.compress().to_bytes();
        let bob_transcript = transcript_key(
            &alice_message,
            &bob_message,
            &shared_bytes,
            &password_hash
        );
        let bob_key = derive_key(&bob_transcript).unwrap();

        let peer_info = {
            let mut payload = [0x7bu8; PEER_INFO_SIZE];
            payload[0] = RSA_PUBLIC_KEY_TYPE;
            payload
        };
        let encrypted = encrypt_packet(&bob_key, 1, &peer_info).unwrap();
        let alice_peer_info = finalize_and_encrypt_detailed(&bob_message, &[0xab; 524]).unwrap();
        assert_eq!(alice_peer_info.len(), PEER_INFO_SIZE + AES_TAG_SIZE);

        let decrypted = decrypt_peer_info(&encrypted).unwrap();
        assert_eq!(decrypted, peer_info);
    }
}
