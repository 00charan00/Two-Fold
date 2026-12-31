import { Timestamp, deleteDoc, doc, setDoc } from 'firebase/firestore';

/**
 * Seeds "`requestedBy` has asked to delete this item", bypassing the rules, so a test can check what the OTHER
 * partner may then do. The request id is `<kind>_<itemId>`, where kind is the collection name.
 */
export async function askToDelete(env, couple, kind, itemId, requestedBy) {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(doc(ctx.firestore(), 'couples', couple, 'deleteRequests', `${kind}_${itemId}`), {
      kind,
      itemId,
      title: 'x',
      requestedBy,
      createdAt: Timestamp.now(),
    });
  });
}

/** Deletes a document bypassing the rules (test set-up only). `ref` is any document reference. */
export async function removeAsAdmin(env, ref) {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await deleteDoc(doc(ctx.firestore(), ref.path));
  });
}
