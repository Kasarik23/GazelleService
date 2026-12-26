import { initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { getFirestore, FieldValue } from "firebase-admin/firestore";
import { onCall, HttpsError } from "firebase-functions/v2/https";

initializeApp();
const db = getFirestore();

/** Руководитель создаёт учётную запись; пароль не хранится в Firestore. */
export const createStaffAccount = onCall(async (request) => {
  if (!request.auth || request.auth.token.role !== "MANAGER") {
    throw new HttpsError("permission-denied", "Только руководитель может создавать пользователей.");
  }
  const { email, password, fullName, role, username } = request.data ?? {};
  if (typeof email !== "string" || typeof password !== "string" || password.length < 8 ||
      typeof fullName !== "string" || typeof username !== "string" ||
      !["DRIVER", "MECHANIC"].includes(role)) {
    throw new HttpsError("invalid-argument", "Проверьте логин, пароль, ФИО и роль. Пароль — минимум 8 символов.");
  }
  try {
    const user = await getAuth().createUser({ email, password, displayName: fullName, disabled: false });
    await getAuth().setCustomUserClaims(user.uid, { role });
    await db.collection("users").doc(user.uid).set({
      uid: user.uid, email, username, fullName, role, active: true,
      vehicleIds: [], createdAt: FieldValue.serverTimestamp(), createdBy: request.auth.uid
    });
    return { uid: user.uid, message: "Учётная запись создана" };
  } catch (error) {
    console.error(error);
    throw new HttpsError("already-exists", "Не удалось создать пользователя. Возможно, логин уже используется.");
  }
});
