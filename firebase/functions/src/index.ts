import { initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { getFirestore, FieldValue } from "firebase-admin/firestore";
import { onCall, HttpsError } from "firebase-functions/v2/https";

initializeApp();

const db = getFirestore();
const auth = getAuth();

export const createStaffAccount = onCall(
  { region: "europe-west1" },
  async (request) => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Сначала войдите в приложение.");
    }

    // Проверяем роль руководителя в Firestore.
    const managerRef = db.collection("users").doc(request.auth.uid);
    const managerDoc = await managerRef.get();
    const manager = managerDoc.data();

    if (
      !managerDoc.exists ||
      manager?.active !== true ||
      !["manager", "MANAGER"].includes(manager?.role)
    ) {
      throw new HttpsError(
        "permission-denied",
        "Только активный руководитель может создавать пользователей."
      );
    }

    const { email, password, fullName, role, username } = request.data ?? {};

    if (
      typeof email !== "string" ||
      typeof password !== "string" ||
      password.length < 8 ||
      typeof fullName !== "string" ||
      !fullName.trim() ||
      typeof username !== "string" ||
      !username.trim() ||
      !["DRIVER", "MECHANIC"].includes(role)
    ) {
      throw new HttpsError(
        "invalid-argument",
        "Проверьте Email, пароль, имя пользователя и роль. Пароль — минимум 8 символов."
      );
    }

    const normalizedUsername = username.trim().toLowerCase();

    const duplicate = await db.collection("users")
      .where("usernameKey", "==", normalizedUsername)
      .limit(1)
      .get();

    if (!duplicate.empty) {
      throw new HttpsError("already-exists", "Этот логин уже занят.");
    }

    let createdUid: string | null = null;

    try {
      const user = await auth.createUser({
        email: email.trim(),
        password,
        displayName: fullName.trim(),
        disabled: false
      });

      createdUid = user.uid;

      await auth.setCustomUserClaims(user.uid, { role });

      await db.collection("users").doc(user.uid).set({
        uid: user.uid,
        email: email.trim(),
        username: username.trim(),
        usernameKey: normalizedUsername,
        fullName: fullName.trim(),
        role,
        active: true,
        vehicleIds: [],
        createdAt: FieldValue.serverTimestamp(),
        createdBy: request.auth.uid
      });

      return {
        uid: user.uid,
        message: "Учётная запись создана"
      };
    } catch (error) {
      if (createdUid) {
        await auth.deleteUser(createdUid).catch(() => {});
      }

      if (error instanceof HttpsError) {
        throw error;
      }

      console.error("createStaffAccount error:", error);

      throw new HttpsError(
        "internal",
        "Не удалось создать учётную запись. Проверьте данные и повторите попытку."
      );
    }
  }
);
