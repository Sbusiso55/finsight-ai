// Helper for registering and signing in with passkeys (fingerprint, face, Windows Hello).
// This wraps the browser's WebAuthn API (navigator.credentials) and talks to the
// /auth/passkey/* endpoints. No fingerprint or face data ever leaves the user's device;
// only a public key and a signed challenge are sent to the server.

import api from './axiosConfig';

const base64UrlToBuffer = (base64url) => {
  const padded = base64url.replace(/-/g, '+').replace(/_/g, '/');
  const padding = '='.repeat((4 - (padded.length % 4)) % 4);
  const binary = atob(padded + padding);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i += 1) bytes[i] = binary.charCodeAt(i);
  return bytes;
};

const bufferToBase64Url = (buffer) => {
  const bytes = new Uint8Array(buffer);
  let binary = '';
  for (let i = 0; i < bytes.length; i += 1) binary += String.fromCharCode(bytes[i]);
  return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
};

/** True if this browser can use passkeys at all. */
export const passkeysSupported = () =>
  typeof window !== 'undefined' &&
  !!window.PublicKeyCredential &&
  !!navigator.credentials;

/** Guesses a friendly device name from the browser, e.g. "Windows PC", "iPhone". */
export const guessDeviceName = () => {
  const ua = navigator.userAgent || '';
  if (/iphone/i.test(ua)) return 'iPhone';
  if (/ipad/i.test(ua)) return 'iPad';
  if (/android/i.test(ua)) return 'Android device';
  if (/macintosh|mac os x/i.test(ua)) return 'Mac';
  if (/windows/i.test(ua)) return 'Windows PC';
  if (/linux/i.test(ua)) return 'Linux device';
  return 'This device';
};

/** Registers a new passkey for the currently logged-in user. */
export async function registerPasskey() {
  if (!passkeysSupported()) {
    throw new Error('This device or browser does not support fingerprint/face sign-in.');
  }

  const { data: start } = await api.post('/auth/passkey/register/start');

  const publicKey = {
    challenge: base64UrlToBuffer(start.challenge),
    rp: { id: start.relyingPartyId, name: start.relyingPartyName },
    user: {
      id: base64UrlToBuffer(bufferToBase64Url(new TextEncoder().encode(start.userId))),
      name: start.userName,
      displayName: start.userName,
    },
    pubKeyCredParams: [
      { type: 'public-key', alg: -7 }, // ES256
      { type: 'public-key', alg: -257 }, // RS256
    ],
    authenticatorSelection: {
      authenticatorAttachment: 'platform',
      userVerification: 'required',
      residentKey: 'preferred',
    },
    timeout: 60000,
    attestation: 'none',
  };

  const credential = await navigator.credentials.create({ publicKey });
  if (!credential) throw new Error('No passkey was created.');

  const response = credential.response;
  await api.post('/auth/passkey/register/finish', {
    ticket: start.ticket,
    deviceName: guessDeviceName(),
    credentialId: bufferToBase64Url(credential.rawId),
    attestationObject: bufferToBase64Url(response.attestationObject),
    clientDataJSON: bufferToBase64Url(response.clientDataJSON),
  });
}

/** Signs in with an existing passkey for the given email. Returns the JWT, like a normal login. */
export async function loginWithPasskey(email) {
  if (!passkeysSupported()) {
    throw new Error('This device or browser does not support fingerprint/face sign-in.');
  }

  const { data: start } = await api.post('/auth/passkey/login/start', { email });

  const publicKey = {
    challenge: base64UrlToBuffer(start.challenge),
    rpId: start.relyingPartyId,
    userVerification: 'required',
    timeout: 60000,
  };

  const credential = await navigator.credentials.get({ publicKey });
  if (!credential) throw new Error('No passkey was used.');

  const response = credential.response;
  const { data } = await api.post('/auth/passkey/login/finish', {
    ticket: start.ticket,
    credentialId: bufferToBase64Url(credential.rawId),
    authenticatorData: bufferToBase64Url(response.authenticatorData),
    clientDataJSON: bufferToBase64Url(response.clientDataJSON),
    signature: bufferToBase64Url(response.signature),
  });

  return data.token;
}

/** Lists the current user's registered passkeys, for the Settings page. */
export async function listPasskeys() {
  const { data } = await api.get('/auth/passkey');
  return data;
}

/** Removes one of the current user's passkeys. */
export async function deletePasskey(id) {
  await api.delete(`/auth/passkey/${id}`);
}
