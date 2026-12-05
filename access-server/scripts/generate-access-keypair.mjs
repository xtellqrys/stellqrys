import { generateKeyPairSync } from 'node:crypto';

const { privateKey, publicKey } = generateKeyPairSync('ed25519');
const publicDer = publicKey.export({ format: 'der', type: 'spki' });
const privateDer = privateKey.export({ format: 'der', type: 'pkcs8' });

console.log('Public key (paste into src-tauri/src/access.rs):');
console.log(publicDer.subarray(publicDer.length - 32).toString('hex'));
console.log('');
console.log('Private key (PKCS#8 DER, base64; store as Worker secret only):');
console.log(privateDer.toString('base64'));
console.log('');
console.log('Do not commit or share the private key.');
