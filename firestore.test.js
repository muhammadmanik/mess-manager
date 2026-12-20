const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_owner_1";
const ADMIN_EMAIL = "mdmanikofficial0@gmail.com";
const STAFF_ADMIN_UID = "staff_admin_777";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function adminDb() {
  return testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
}

function staffAdminDb() {
  return testEnv
    .authenticatedContext(STAFF_ADMIN_UID, { phone_number: "+8801711223344" })
    .firestore();
}

function aliceDb() {
  return testEnv
    .authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true, phone_number: "+8801711000000" })
    .firestore();
}

function bobDb() {
  return testEnv
    .authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true })
    .firestore();
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users are denied across all collections", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("packages").get());
  await assertFails(db.collection("customers").get());
  await assertFails(db.collection("extra_food_entries").get());
  await assertFails(db.collection("billing_cycles").get());
  await assertFails(db.collection("payments").get());
  await assertFails(db.collection("admins").get());
});

test("Email spoofing and unauthorized admin grants are rejected", async () => {
  const spoofDb = testEnv
    .authenticatedContext("spoof_uid", { email: ADMIN_EMAIL, email_verified: false })
    .firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(
    spoofDb.collection("packages").doc("pkg_3_meals").set({
      name: "Three Meals",
      nameBn: "৩ বেলা",
      pricePoisha: 380000,
      mealsPerDay: 3,
      includedMeals: ["breakfast", "lunch", "dinner"],
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Non-owner cannot grant admin privileges
  await assertFails(
    aliceDb().collection("admins").doc(ALICE_UID).set({
      uid: ALICE_UID,
      label: "Rogue Admin",
      addedBy: ALICE_UID,
      createdAt: now,
    })
  );

  // Root owner cannot authorize a user without an active customer profile
  await assertFails(
    adminDb().collection("admins").doc(STAFF_ADMIN_UID).set({
      uid: STAFF_ADMIN_UID,
      label: "Manager",
      addedBy: ADMIN_UID,
      createdAt: now,
    })
  );

  // Seed active customer profile for STAFF_ADMIN_UID
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("customers").doc(STAFF_ADMIN_UID).set({
      userId: STAFF_ADMIN_UID,
      fullName: "Manager Karim",
      phone: "+8801711223344",
      packageId: "pkg_3_meals",
      packageName: "3 Meals Per Day",
      packagePricePoisha: 380000,
      joiningDate: "2026-12-01",
      status: "active",
      creditBalancePoisha: 0,
      createdAt: now,
      updatedAt: now,
    });
  });

  // Root owner can authorize an active customer UID as staff admin
  await assertSucceeds(
    adminDb().collection("admins").doc(STAFF_ADMIN_UID).set({
      uid: STAFF_ADMIN_UID,
      label: "Manager",
      addedBy: ADMIN_UID,
      createdAt: now,
    })
  );

  // Authorized staff admin can manage packages, but cannot manage /admins list
  await assertSucceeds(
    staffAdminDb().collection("packages").doc("pkg_3_meals").set({
      name: "Three Meals",
      nameBn: "৩ বেলা",
      pricePoisha: 380000,
      mealsPerDay: 3,
      includedMeals: ["breakfast", "lunch", "dinner"],
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(staffAdminDb().collection("admins").get());
});

test("Pending customer registration enforces pending status, no package auto-assign, and blocks mess mutations until approved", async () => {
  const now = new Date(Date.now() - 1000);

  // Customer cannot self-create active user or admin role
  await assertFails(
    aliceDb().collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Alice",
      role: "admin",
      language: "en",
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb().collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Alice",
      role: "customer",
      language: "en",
      status: "active",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid pending user creation succeeds
  await assertSucceeds(
    aliceDb().collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Alice Rahman",
      email: "alice@example.com",
      phone: "+8801711000000",
      role: "customer",
      language: "en",
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Customer cannot self-activate or self-assign a package in /customers
  await assertFails(
    aliceDb().collection("customers").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Alice Rahman",
      phone: "+8801711000000",
      email: "alice@example.com",
      packageId: "pkg_3_meals",
      packageName: "3 Meals Per Day",
      packagePricePoisha: 380000,
      joiningDate: "2026-12-14",
      status: "active",
      creditBalancePoisha: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid pending customer profile without package succeeds
  await assertSucceeds(
    aliceDb().collection("customers").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Alice Rahman",
      phone: "+8801711000000",
      email: "alice@example.com",
      packageId: "",
      packageName: "",
      packagePricePoisha: 0,
      joiningDate: "2026-12-14",
      status: "pending",
      creditBalancePoisha: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Customer cannot self-activate on update
  await assertFails(
    aliceDb().collection("customers").doc(ALICE_UID).update({
      status: "active",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Pending customer cannot submit absence or payment requests before Admin approves them
  await assertFails(
    aliceDb().collection("absence_requests").doc("abs_while_pending").set({
      userId: ALICE_UID,
      customerId: ALICE_UID,
      customerName: "Alice Rahman",
      billingMonth: "2026-12",
      startDate: "2026-12-15",
      endDate: "2026-12-16",
      daysCount: 2,
      absenceType: "full_day",
      mealsSkippedCount: 6,
      deductionPoisha: 0,
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Admin approves customer and assigns package
  await assertSucceeds(
    adminDb().collection("customers").doc(ALICE_UID).update({
      packageId: "pkg_3_meals",
      packageName: "3 Meals Per Day",
      packagePricePoisha: 380000,
      status: "active",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Now active customer can update their own contact details & language, without escalating role
  await assertSucceeds(
    aliceDb().collection("users").doc(ALICE_UID).update({
      language: "bn",
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertFails(
    aliceDb().collection("users").doc(ALICE_UID).update({
      role: "admin",
      updatedAt: new Date(Date.now() - 300),
    })
  );
});

test("Customer isolation: Alice cannot read Bob profile, bills, extra food, or payments", async () => {
  const now = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("customers").doc(BOB_UID).set({
      userId: BOB_UID,
      fullName: "Bob Hasan",
      phone: "+8801811000000",
      packageId: "pkg_3_meals",
      packageName: "Three Meals",
      packagePricePoisha: 380000,
      joiningDate: "2026-12-01",
      status: "active",
      creditBalancePoisha: 0,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("billing_cycles").doc(`${BOB_UID}_2026-12`).set({
      userId: BOB_UID,
      customerId: BOB_UID,
      customerName: "Bob Hasan",
      billingMonth: "2026-12",
      packageId: "pkg_3_meals",
      packageName: "Three Meals",
      packagePricePoisha: 380000,
      absenceDeductionPoisha: 0,
      extraFoodTotalPoisha: 4000,
      otherChargesPoisha: 0,
      creditsAppliedPoisha: 0,
      finalBillPoisha: 384000,
      totalPaidPoisha: 200000,
      remainingDuePoisha: 184000,
      advanceCreditPoisha: 0,
      status: "partial",
      locked: false,
      createdAt: now,
      updatedAt: now,
    });
  });

  await assertFails(aliceDb().collection("customers").doc(BOB_UID).get());
  await assertFails(aliceDb().collection("billing_cycles").doc(`${BOB_UID}_2026-12`).get());
  await assertFails(aliceDb().collection("customers").get());
  await assertFails(aliceDb().collection("billing_cycles").get());

  await assertSucceeds(aliceDb().collection("customers").where("userId", "==", ALICE_UID).get());
  await assertSucceeds(aliceDb().collection("billing_cycles").where("userId", "==", ALICE_UID).get());

  await assertSucceeds(adminDb().collection("customers").get());
  await assertSucceeds(adminDb().collection("billing_cycles").get());
});

test("Extra food price integrity: active customer must match catalog unitPricePoisha and cannot alter prices", async () => {
  const now = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("customers").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Alice Rahman",
      phone: "+8801711000000",
      packageId: "pkg_3_meals",
      packageName: "3 Meals Per Day",
      packagePricePoisha: 380000,
      joiningDate: "2026-12-01",
      status: "active",
      creditBalancePoisha: 0,
      createdAt: now,
      updatedAt: now,
    });
  });

  await assertSucceeds(
    adminDb().collection("extra_food_items").doc("item_egg").set({
      name: "Egg",
      nameBn: "ডিম",
      category: "breakfast",
      pricePoisha: 2000,
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Tampered unitPricePoisha fails
  await assertFails(
    aliceDb().collection("extra_food_entries").doc("entry_bad").set({
      userId: ALICE_UID,
      customerId: ALICE_UID,
      customerName: "Alice",
      billingMonth: "2026-12",
      entryDate: "2026-12-14",
      mealType: "breakfast",
      foodItemId: "item_egg",
      foodName: "Egg",
      quantity: 2,
      unitPricePoisha: 500,
      totalPricePoisha: 1000,
      status: "pending",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Customer cannot self-approve extra food (must start pending)
  await assertFails(
    aliceDb().collection("extra_food_entries").doc("entry_auto_approved").set({
      userId: ALICE_UID,
      customerId: ALICE_UID,
      customerName: "Alice",
      billingMonth: "2026-12",
      entryDate: "2026-12-14",
      mealType: "breakfast",
      foodItemId: "item_egg",
      foodName: "Egg",
      quantity: 2,
      unitPricePoisha: 2000,
      totalPricePoisha: 4000,
      status: "approved",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Valid price matching catalog & pending status succeeds
  await assertSucceeds(
    aliceDb().collection("extra_food_entries").doc("entry_ok").set({
      userId: ALICE_UID,
      customerId: ALICE_UID,
      customerName: "Alice",
      billingMonth: "2026-12",
      entryDate: "2026-12-14",
      mealType: "breakfast",
      foodItemId: "item_egg",
      foodName: "Egg",
      quantity: 2,
      unitPricePoisha: 2000,
      totalPricePoisha: 4000,
      status: "pending",
      submissionGroupId: "grp_1",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Customer CAN run idempotency pre-check get() on non-existent UID-scoped extra_food_entries doc,
  // but CANNOT probe another user's doc ID
  await assertSucceeds(
    aliceDb().collection("extra_food_entries").doc(`cust_${ALICE_UID}_grp2_0`).get()
  );
  await assertFails(
    aliceDb().collection("extra_food_entries").doc(`cust_${BOB_UID}_grp2_0`).get()
  );

  // Valid custom extra food entry with status recorded & custom_ prefix succeeds (including batch commit)
  const aDb = aliceDb();
  const customBatch = aDb.batch();
  const cNow = new Date(Date.now() - 1000);
  customBatch.set(aDb.collection("extra_food_entries").doc(`cust_${ALICE_UID}_grp2_0`), {
    userId: ALICE_UID,
    customerId: ALICE_UID,
    customerName: "Alice",
    billingMonth: "2026-12",
    entryDate: "2026-12-15",
    mealType: "lunch",
    foodItemId: "custom_abc12345",
    foodName: "Special Paratha",
    quantity: 2,
    unitPricePoisha: 5000,
    totalPricePoisha: 10000,
    status: "recorded",
    source: "custom",
    creatorRole: "customer",
    submissionGroupId: "grp_2",
    createdAt: cNow,
    updatedAt: cNow,
  });
  customBatch.set(aDb.collection("extra_food_entries").doc(`cust_${ALICE_UID}_grp2_1`), {
    userId: ALICE_UID,
    customerId: ALICE_UID,
    customerName: "Alice",
    billingMonth: "2026-12",
    entryDate: "2026-12-15",
    mealType: "lunch",
    foodItemId: "item_egg",
    foodName: "Egg",
    quantity: 1,
    unitPricePoisha: 2000,
    totalPricePoisha: 2000,
    status: "recorded",
    source: "catalog",
    creatorRole: "customer",
    submissionGroupId: "grp_2",
    createdAt: cNow,
    updatedAt: cNow,
  });
  await assertSucceeds(customBatch.commit());

  await assertFails(
    aliceDb().collection("extra_food_entries").doc("entry_ok").update({
      quantity: 1,
      totalPricePoisha: 2000,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    adminDb().collection("extra_food_entries").doc("entry_ok").update({
      quantity: 3,
      totalPricePoisha: 6000,
      status: "corrected",
      note: "Adjusted after review",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Absence requests and payments: active customers submit pending requests; admin verifies", async () => {
  const now = new Date(Date.now() - 1000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("customers").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Alice Rahman",
      phone: "+8801711000000",
      packageId: "pkg_3_meals",
      packageName: "3 Meals Per Day",
      packagePricePoisha: 380000,
      joiningDate: "2026-12-01",
      status: "active",
      creditBalancePoisha: 0,
      createdAt: new Date(Date.now() - 5000),
      updatedAt: new Date(Date.now() - 5000),
    });
  });

  await assertFails(
    aliceDb().collection("absence_requests").doc("abs_bad").set({
      userId: ALICE_UID,
      customerId: ALICE_UID,
      customerName: "Alice",
      billingMonth: "2026-12",
      startDate: "2026-12-10",
      endDate: "2026-12-14",
      daysCount: 5,
      absenceType: "full_day",
      mealsSkippedCount: 15,
      deductionPoisha: 63335,
      status: "approved",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb().collection("absence_requests").doc("abs_ok").set({
      userId: ALICE_UID,
      customerId: ALICE_UID,
      customerName: "Alice",
      billingMonth: "2026-12",
      startDate: "2026-12-10",
      endDate: "2026-12-14",
      daysCount: 5,
      absenceType: "full_day",
      mealsSkippedCount: 15,
      reason: "Visiting home",
      deductionPoisha: 0,
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    aliceDb().collection("payments").doc("pay_bad").set({
      userId: ALICE_UID,
      customerId: ALICE_UID,
      customerName: "Alice",
      billingMonth: "2026-12",
      amountPoisha: 200000,
      paymentMethod: "bkash",
      paymentType: "advance",
      paymentDate: "2026-12-01",
      status: "verified",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb().collection("payments").doc("pay_ok").set({
      userId: ALICE_UID,
      customerId: ALICE_UID,
      customerName: "Alice",
      billingMonth: "2026-12",
      amountPoisha: 200000,
      paymentMethod: "bkash",
      paymentType: "advance",
      transactionRef: "TRX998877",
      paymentDate: "2026-12-01",
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb().collection("payments").doc("pay_ok").update({
      status: "verified",
      verifiedBy: ADMIN_UID,
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Phone+Password internal email users stay pending, cannot escalate role, and stay isolated", async () => {
  const now = new Date(Date.now() - 1000);
  const PHONE_USER_UID = "phone_pass_user_1";
  const phoneUserDb = testEnv
    .authenticatedContext(PHONE_USER_UID, {
      email: "8801719998887@phone.messmanager.app",
      email_verified: false,
    })
    .firestore();

  // Cannot create admin role or active status
  await assertFails(
    phoneUserDb.collection("users").doc(PHONE_USER_UID).set({
      userId: PHONE_USER_UID,
      fullName: "Karim Uddin",
      phone: "+8801719998887",
      role: "admin",
      language: "en",
      status: "active",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid pending registration without synthetic email succeeds
  await assertSucceeds(
    phoneUserDb.collection("users").doc(PHONE_USER_UID).set({
      userId: PHONE_USER_UID,
      fullName: "Karim Uddin",
      phone: "+8801719998887",
      role: "customer",
      language: "en",
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    phoneUserDb.collection("customers").doc(PHONE_USER_UID).set({
      userId: PHONE_USER_UID,
      fullName: "Karim Uddin",
      phone: "+8801719998887",
      packageId: "",
      packageName: "",
      packagePricePoisha: 0,
      joiningDate: "2026-12-14",
      status: "pending",
      creditBalancePoisha: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cannot self-activate or write to admins collection
  await assertFails(
    phoneUserDb.collection("customers").doc(PHONE_USER_UID).update({
      status: "active",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(phoneUserDb.collection("admins").get());
  await assertFails(phoneUserDb.collection("customers").doc(BOB_UID).get());
});

test("First-time customer advance setup atomic batch & replay protection", async () => {
  const now = new Date(Date.now() - 2000);
  const NEW_UID = "new_cust_adv_1";
  const newCustDb = testEnv
    .authenticatedContext(NEW_UID, {
      email: "8801718887776@phone.messmanager.app",
      email_verified: false,
    })
    .firestore();

  // Admin creates dynamic meal packages (including active 2M, active 4M, and inactive 1M)
  await assertSucceeds(
    adminDb().collection("packages").doc("pkg_2_meals").set({
      name: "2 Meals Per Day",
      nameBn: "২ বেলা",
      pricePoisha: 320000,
      mealsPerDay: 2,
      includedMeals: ["lunch", "dinner"],
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb().collection("packages").doc("pkg_4_meals").set({
      name: "4 Meals Deluxe",
      nameBn: "৪ বেলা ডিলাক্স",
      pricePoisha: 450000,
      mealsPerDay: 4,
      includedMeals: ["breakfast", "lunch", "dinner"],
      description: "Includes evening snack",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb().collection("packages").doc("pkg_1_inactive").set({
      name: "1 Meal Archived",
      nameBn: "১ বেলা",
      pricePoisha: 180000,
      mealsPerDay: 1,
      includedMeals: ["lunch"],
      active: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Registration creates pending customer with initialAdvanceCompleted = false
  await assertSucceeds(
    newCustDb.collection("customers").doc(NEW_UID).set({
      userId: NEW_UID,
      fullName: "Nadia Islam",
      phone: "+8801718887776",
      packageId: "",
      packageName: "",
      packagePricePoisha: 0,
      joiningDate: "2026-12-14",
      mealStartingDate: "",
      initialAdvanceAmountPoisha: 0,
      initialAdvanceCompleted: false,
      status: "pending",
      creditBalancePoisha: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Registration notification with customer metadata succeeds for own UID, fails if spoofing another UID
  await assertSucceeds(
    newCustDb.collection("notifications").doc("notif_reg_1").set({
      userId: "admin",
      targetRole: "admin",
      title: "New Customer Pending Approval",
      titleBn: "নতুন সদস্য",
      message: "Nadia Islam (+8801718887776) registered.",
      messageBn: "নাদিয়া ইসলাম নিবন্ধন করেছেন।",
      category: "customer",
      relatedCustomerId: NEW_UID,
      relatedCustomerName: "Nadia Islam",
      relatedCustomerPhone: "+8801718887776",
      registrationTimeLabel: "2026-12-14 03:30 PM",
      read: false,
      createdAt: now,
    })
  );
  await assertFails(
    newCustDb.collection("notifications").doc("notif_spoof").set({
      userId: "admin",
      targetRole: "admin",
      title: "Spoof",
      titleBn: "Spoof",
      message: "Spoof",
      messageBn: "Spoof",
      category: "customer",
      relatedCustomerId: BOB_UID,
      read: false,
      createdAt: now,
    })
  );

  // Pending customer CANNOT forge a verified payment or standalone advance payment without completing setup
  await assertFails(
    newCustDb.collection("payments").doc("pay_standalone_bad").set({
      userId: NEW_UID,
      customerId: NEW_UID,
      customerName: "Nadia Islam",
      billingMonth: "2026-12",
      amountPoisha: 200000,
      paymentMethod: "cash",
      paymentType: "advance",
      paymentDate: "2026-12-14",
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Customer CANNOT choose an inactive package during initial setup
  const inactivePkgBatch = newCustDb.batch();
  const inactNow = new Date(Date.now() - 650);
  inactivePkgBatch.set(newCustDb.collection("security_deposits").doc(NEW_UID), {
    userId: NEW_UID,
    customerId: NEW_UID,
    customerName: "Nadia Islam",
    originalAmountPoisha: 200000,
    refundedAmountPoisha: 0,
    remainingAmountPoisha: 200000,
    depositDate: "2026-12-14",
    mealStartingDate: "2026-12-15",
    paymentMethod: "cash",
    status: "held",
    createdAt: inactNow,
    updatedAt: inactNow,
  });
  inactivePkgBatch.update(newCustDb.collection("customers").doc(NEW_UID), {
    packageId: "pkg_1_inactive",
    packageName: "1 Meal Archived",
    packagePricePoisha: 180000,
    mealsPerDay: 1,
    initialAdvanceAmountPoisha: 200000,
    mealStartingDate: "2026-12-15",
    initialAdvanceCompleted: true,
    securityDepositPoisha: 200000,
    securityDepositDate: "2026-12-14",
    securityDepositStatus: "held",
    updatedAt: inactNow,
  });
  await assertFails(inactivePkgBatch.commit());

  // Customer CANNOT choose a tampered package price during initial setup
  const badPkgBatch = newCustDb.batch();
  const badNow = new Date(Date.now() - 600);
  badPkgBatch.set(newCustDb.collection("security_deposits").doc(NEW_UID), {
    userId: NEW_UID,
    customerId: NEW_UID,
    customerName: "Nadia Islam",
    originalAmountPoisha: 200000,
    refundedAmountPoisha: 0,
    remainingAmountPoisha: 200000,
    depositDate: "2026-12-14",
    mealStartingDate: "2026-12-15",
    paymentMethod: "cash",
    status: "held",
    createdAt: badNow,
    updatedAt: badNow,
  });
  badPkgBatch.update(newCustDb.collection("customers").doc(NEW_UID), {
    packageId: "pkg_2_meals",
    packageName: "2 Meals Per Day",
    packagePricePoisha: 1000,
    mealsPerDay: 2,
    initialAdvanceAmountPoisha: 200000,
    mealStartingDate: "2026-12-15",
    initialAdvanceCompleted: true,
    securityDepositPoisha: 200000,
    securityDepositDate: "2026-12-14",
    securityDepositStatus: "held",
    updatedAt: badNow,
  });
  await assertFails(badPkgBatch.commit());

  // Atomic batch: select pkg_2_meals + create lifetime /security_deposits/{uid} + create /payments/dep_init_{uid} + mark initialAdvanceCompleted = true
  const batch = newCustDb.batch();
  const batchNow = new Date(Date.now() - 500);
  batch.set(newCustDb.collection("security_deposits").doc(NEW_UID), {
    userId: NEW_UID,
    customerId: NEW_UID,
    customerName: "Nadia Islam",
    originalAmountPoisha: 200000,
    refundedAmountPoisha: 0,
    remainingAmountPoisha: 200000,
    depositDate: "2026-12-14",
    mealStartingDate: "2026-12-15",
    paymentMethod: "cash",
    status: "held",
    notes: "Initial security deposit (Meal start: 2026-12-15)",
    createdAt: batchNow,
    updatedAt: batchNow,
  });
  batch.set(newCustDb.collection("payments").doc(`dep_init_${NEW_UID}`), {
    userId: NEW_UID,
    customerId: NEW_UID,
    customerName: "Nadia Islam",
    billingMonth: "2026-12",
    amountPoisha: 200000,
    paymentMethod: "cash",
    paymentType: "security_deposit",
    paymentDate: "2026-12-14",
    notes: "Initial security deposit (refundable)",
    status: "verified",
    createdAt: batchNow,
    updatedAt: batchNow,
  });
  batch.update(newCustDb.collection("customers").doc(NEW_UID), {
    packageId: "pkg_2_meals",
    packageName: "2 Meals Per Day",
    packagePricePoisha: 320000,
    mealsPerDay: 2,
    initialAdvanceAmountPoisha: 200000,
    mealStartingDate: "2026-12-15",
    initialAdvanceCompleted: true,
    securityDepositPoisha: 200000,
    securityDepositDate: "2026-12-14",
    securityDepositStatus: "held",
    updatedAt: batchNow,
  });
  await assertSucceeds(batch.commit());

  // Customer CANNOT change package or overwrite securityDepositPoisha / mealStartingDate once completed
  await assertFails(
    newCustDb.collection("customers").doc(NEW_UID).update({
      packageId: "pkg_3_meals",
      packageName: "3 Meals Per Day",
      packagePricePoisha: 380000,
      mealsPerDay: 3,
      updatedAt: new Date(Date.now() - 250),
    })
  );
  await assertFails(
    newCustDb.collection("customers").doc(NEW_UID).update({
      initialAdvanceAmountPoisha: 500000,
      mealStartingDate: "2026-12-20",
      initialAdvanceCompleted: true,
      securityDepositPoisha: 500000,
      securityDepositDate: "2026-12-20",
      securityDepositStatus: "held",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Customer CANNOT update or delete their security_deposits ledger entry
  await assertFails(
    newCustDb.collection("security_deposits").doc(NEW_UID).update({
      refundedAmountPoisha: 200000,
      remainingAmountPoisha: 0,
      status: "refunded",
      updatedAt: new Date(Date.now() - 150),
    })
  );
  await assertFails(newCustDb.collection("security_deposits").doc(NEW_UID).delete());

  // Admin CAN edit security deposit & customer meal starting date
  await assertSucceeds(
    adminDb().collection("customers").doc(NEW_UID).update({
      initialAdvanceAmountPoisha: 250000,
      securityDepositPoisha: 250000,
      mealStartingDate: "2026-12-16",
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertSucceeds(
    adminDb().collection("security_deposits").doc(NEW_UID).update({
      originalAmountPoisha: 250000,
      remainingAmountPoisha: 250000,
      mealStartingDate: "2026-12-16",
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Dynamic 4-meal package initial setup also succeeds cleanly
  const FOUR_M_UID = "new_cust_4meals_1";
  const fourMealDb = testEnv
    .authenticatedContext(FOUR_M_UID, { email: "8801718887779@phone.messmanager.app", email_verified: false })
    .firestore();
  await assertSucceeds(
    fourMealDb.collection("customers").doc(FOUR_M_UID).set({
      userId: FOUR_M_UID,
      fullName: "Tariq Mahmud",
      phone: "+8801718887779",
      packageId: "",
      packageName: "",
      packagePricePoisha: 0,
      joiningDate: "2026-12-15",
      mealStartingDate: "",
      initialAdvanceAmountPoisha: 0,
      initialAdvanceCompleted: false,
      status: "pending",
      creditBalancePoisha: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  const b4 = fourMealDb.batch();
  const b4Now = new Date(Date.now() - 90);
  b4.set(fourMealDb.collection("security_deposits").doc(FOUR_M_UID), {
    userId: FOUR_M_UID,
    customerId: FOUR_M_UID,
    customerName: "Tariq Mahmud",
    originalAmountPoisha: 300000,
    refundedAmountPoisha: 0,
    remainingAmountPoisha: 300000,
    depositDate: "2026-12-15",
    mealStartingDate: "2026-12-16",
    paymentMethod: "bkash",
    status: "held",
    createdAt: b4Now,
    updatedAt: b4Now,
  });
  b4.set(fourMealDb.collection("payments").doc(`dep_init_${FOUR_M_UID}`), {
    userId: FOUR_M_UID,
    customerId: FOUR_M_UID,
    customerName: "Tariq Mahmud",
    billingMonth: "2026-12",
    amountPoisha: 300000,
    paymentMethod: "bkash",
    paymentType: "security_deposit",
    paymentDate: "2026-12-15",
    status: "verified",
    createdAt: b4Now,
    updatedAt: b4Now,
  });
  b4.update(fourMealDb.collection("customers").doc(FOUR_M_UID), {
    packageId: "pkg_4_meals",
    packageName: "4 Meals Deluxe",
    packagePricePoisha: 450000,
    mealsPerDay: 4,
    initialAdvanceAmountPoisha: 300000,
    mealStartingDate: "2026-12-16",
    initialAdvanceCompleted: true,
    securityDepositPoisha: 300000,
    securityDepositDate: "2026-12-15",
    securityDepositStatus: "held",
    updatedAt: b4Now,
  });
  await assertSucceeds(b4.commit());
});

test("Admin manual extra food entry, edit, and immutable audit log with customerId", async () => {
  const now = new Date(Date.now() - 2000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("customers").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Alice Rahman",
      phone: "+8801711000000",
      packageId: "pkg_3_meals",
      packageName: "3 Meals Per Day",
      packagePricePoisha: 380000,
      joiningDate: "2026-12-01",
      mealStartingDate: "2026-12-01",
      initialAdvanceAmountPoisha: 200000,
      initialAdvanceCompleted: true,
      status: "active",
      creditBalancePoisha: 0,
      createdAt: new Date(Date.now() - 5000),
      updatedAt: new Date(Date.now() - 5000),
    });
  });

  // Customer cannot create manual extra food entry without valid catalog item
  await assertFails(
    aliceDb().collection("extra_food_entries").doc("manual_bad").set({
      userId: ALICE_UID,
      customerId: ALICE_UID,
      customerName: "Alice Rahman",
      billingMonth: "2026-12",
      entryDate: "2026-12-14",
      mealType: "lunch",
      foodItemId: "manual_admin_entry",
      foodName: "Mutton Biryani",
      quantity: 1,
      unitPricePoisha: 22000,
      totalPricePoisha: 22000,
      status: "recorded",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Admin can create manual extra food entry with custom name & price
  await assertSucceeds(
    adminDb().collection("extra_food_entries").doc("manual_ok_1").set({
      userId: ALICE_UID,
      customerId: ALICE_UID,
      customerName: "Alice Rahman",
      billingMonth: "2026-12",
      entryDate: "2026-12-14",
      mealType: "lunch",
      foodItemId: "manual_admin_entry",
      foodName: "Mutton Biryani",
      quantity: 2,
      unitPricePoisha: 22000,
      totalPricePoisha: 44000,
      status: "recorded",
      note: "Guest lunch",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Admin can update name, unit price, quantity, date, status, and note
  await assertSucceeds(
    adminDb().collection("extra_food_entries").doc("manual_ok_1").update({
      foodName: "Special Mutton Biryani",
      quantity: 2,
      unitPricePoisha: 25000,
      totalPricePoisha: 50000,
      entryDate: "2026-12-14",
      billingMonth: "2026-12",
      mealType: "dinner",
      status: "corrected",
      note: "Adjusted unit price",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Admin can write customer-linked audit log; cannot update or delete it
  await assertSucceeds(
    adminDb().collection("audit_logs").doc("audit_1").set({
      actorUid: ADMIN_UID,
      actorName: "Mess Owner",
      action: "EXTRA_FOOD_ADMIN_ADDED",
      entityType: "extra_food_entry",
      entityId: "manual_ok_1",
      customerId: ALICE_UID,
      summary: "Added Mutton Biryani x2 @ ৳220",
      createdAt: now,
    })
  );
  await assertFails(adminDb().collection("audit_logs").doc("audit_1").delete());
  await assertFails(aliceDb().collection("audit_logs").get());
});

test("Security deposit refunds prevent over-refund, preserve immutability, and isolate customers", async () => {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("security_deposits").doc(ALICE_UID).set({
      userId: ALICE_UID,
      customerId: ALICE_UID,
      customerName: "Alice Rahman",
      originalAmountPoisha: 200000,
      refundedAmountPoisha: 0,
      remainingAmountPoisha: 200000,
      depositDate: "2026-12-01",
      mealStartingDate: "2026-12-01",
      paymentMethod: "cash",
      status: "held",
      createdAt: now,
      updatedAt: now,
    });
  });

  // Bob cannot read Alice's deposit or refunds
  await assertFails(bobDb().collection("security_deposits").doc(ALICE_UID).get());
  await assertFails(bobDb().collection("refunds").get());

  // Alice can read her own deposit
  await assertSucceeds(aliceDb().collection("security_deposits").where("userId", "==", ALICE_UID).get());

  // Over-refund or inconsistent remainingAmountPoisha fails rules
  await assertFails(
    adminDb().collection("security_deposits").doc(ALICE_UID).update({
      refundedAmountPoisha: 250000,
      remainingAmountPoisha: -50000,
      status: "refunded",
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Valid full refund + immutable RefundRecord succeeds
  await assertSucceeds(
    adminDb().collection("security_deposits").doc(ALICE_UID).update({
      refundedAmountPoisha: 200000,
      remainingAmountPoisha: 0,
      status: "refunded",
      refundDate: "2027-01-15",
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertSucceeds(
    adminDb().collection("refunds").doc("ref_alice_1").set({
      userId: ALICE_UID,
      customerId: ALICE_UID,
      customerName: "Alice Rahman",
      refundType: "security_deposit",
      amountPoisha: 200000,
      refundMethod: "bkash",
      refundDate: "2027-01-15",
      processedBy: ADMIN_UID,
      depositId: ALICE_UID,
      createdAt: new Date(Date.now() - 100),
    })
  );

  // Refunds cannot be created by customer or updated/deleted by anyone
  await assertFails(
    aliceDb().collection("refunds").doc("ref_bad").set({
      userId: ALICE_UID,
      customerId: ALICE_UID,
      customerName: "Alice Rahman",
      refundType: "security_deposit",
      amountPoisha: 50000,
      refundMethod: "cash",
      refundDate: "2027-01-15",
      processedBy: ALICE_UID,
      createdAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(adminDb().collection("refunds").doc("ref_alice_1").delete());
  await assertFails(adminDb().collection("security_deposits").doc(ALICE_UID).delete());
});

test("Closed customer is strictly read-only, closure bill is locked & immutable, and multi-item extra food batch works", async () => {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("extra_food_items").doc("item_egg").set({
      name: "Egg",
      nameBn: "ডিম",
      category: "breakfast",
      pricePoisha: 2000,
      active: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("extra_food_items").doc("item_tea").set({
      name: "Milk Tea",
      nameBn: "দুধ চা",
      category: "all",
      pricePoisha: 1500,
      active: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("customers").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Alice Rahman",
      phone: "+8801711000000",
      packageId: "pkg_3_meals",
      packageName: "3 Meals Per Day",
      packagePricePoisha: 380000,
      joiningDate: "2027-01-01",
      mealStartingDate: "2027-01-01",
      status: "active",
      creditBalancePoisha: 0,
      createdAt: now,
      updatedAt: now,
    });
  });

  // Active Alice submits multi-item batch (2 items in one submissionGroupId, both pending)
  const aDb = aliceDb();
  const batch = aDb.batch();
  const batchNow = new Date(Date.now() - 1000);
  batch.set(aDb.collection("extra_food_entries").doc("batch_grp1_0"), {
    userId: ALICE_UID,
    customerId: ALICE_UID,
    customerName: "Alice Rahman",
    billingMonth: "2027-01",
    entryDate: "2027-01-10",
    mealType: "breakfast",
    foodItemId: "item_egg",
    foodName: "Egg",
    quantity: 2,
    unitPricePoisha: 2000,
    totalPricePoisha: 4000,
    status: "pending",
    submissionGroupId: "grp_1",
    createdAt: batchNow,
    updatedAt: batchNow,
  });
  batch.set(aDb.collection("extra_food_entries").doc("batch_grp1_1"), {
    userId: ALICE_UID,
    customerId: ALICE_UID,
    customerName: "Alice Rahman",
    billingMonth: "2027-01",
    entryDate: "2027-01-10",
    mealType: "breakfast",
    foodItemId: "item_tea",
    foodName: "Milk Tea",
    quantity: 1,
    unitPricePoisha: 1500,
    totalPricePoisha: 1500,
    status: "pending",
    submissionGroupId: "grp_1",
    createdAt: batchNow,
    updatedAt: batchNow,
  });
  await assertSucceeds(batch.commit());

  // Admin creates locked closure bill & closes membership
  await assertSucceeds(
    adminDb().collection("billing_cycles").doc(`${ALICE_UID}_2027-01`).set({
      userId: ALICE_UID,
      customerId: ALICE_UID,
      customerName: "Alice Rahman",
      billingMonth: "2027-01",
      packageId: "pkg_3_meals",
      packageName: "3 Meals Per Day",
      packagePricePoisha: 183871,
      absenceDeductionPoisha: 0,
      extraFoodTotalPoisha: 0,
      otherChargesPoisha: 0,
      creditsAppliedPoisha: 0,
      finalBillPoisha: 183871,
      totalPaidPoisha: 183871,
      remainingDuePoisha: 0,
      advanceCreditPoisha: 0,
      status: "finalized",
      locked: true,
      serviceDays: 15,
      daysInMonth: 31,
      totalApprovedAbsenceDays: 0,
      eligibleAbsenceDays: 0,
      nonDeductibleAbsenceDays: 0,
      closureBill: true,
      createdAt: batchNow,
      updatedAt: batchNow,
    })
  );
  await assertSucceeds(
    adminDb().collection("customers").doc(ALICE_UID).update({
      status: "closed",
      leavingDate: "2027-01-15",
      updatedAt: batchNow,
    })
  );

  // Locked closure bill cannot be modified or deleted even by admin
  await assertFails(
    adminDb().collection("billing_cycles").doc(`${ALICE_UID}_2027-01`).update({
      finalBillPoisha: 100000,
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(adminDb().collection("billing_cycles").doc(`${ALICE_UID}_2027-01`).delete());

  // Closed customer CANNOT submit extra food, absence requests, or payments, or edit profile
  await assertFails(
    aliceDb().collection("extra_food_entries").doc("after_close_extra").set({
      userId: ALICE_UID,
      customerId: ALICE_UID,
      customerName: "Alice Rahman",
      billingMonth: "2027-01",
      entryDate: "2027-01-16",
      mealType: "lunch",
      foodItemId: "item_egg",
      foodName: "Egg",
      quantity: 1,
      unitPricePoisha: 2000,
      totalPricePoisha: 2000,
      status: "pending",
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(
    aliceDb().collection("absence_requests").doc("after_close_abs").set({
      userId: ALICE_UID,
      customerId: ALICE_UID,
      customerName: "Alice Rahman",
      billingMonth: "2027-01",
      startDate: "2027-01-16",
      endDate: "2027-01-18",
      daysCount: 3,
      absenceType: "full_day",
      mealsSkippedCount: 9,
      deductionPoisha: 0,
      status: "pending",
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(
    aliceDb().collection("customers").doc(ALICE_UID).update({
      fullName: "Alice Edited",
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Closed customer CAN still read her own statements and profile
  await assertSucceeds(aliceDb().collection("customers").doc(ALICE_UID).get());
  await assertSucceeds(aliceDb().collection("billing_cycles").where("userId", "==", ALICE_UID).get());
});

test("Idempotent security deposit payment backfill enforces exact deposit amount and blocks forged deposits", async () => {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("customers").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Alice Rahman",
      phone: "+8801711000000",
      packageId: "pkg_3_meals",
      packageName: "3 Meals Per Day",
      packagePricePoisha: 380000,
      mealsPerDay: 3,
      joiningDate: "2026-12-01",
      mealStartingDate: "2026-12-01",
      initialAdvanceAmountPoisha: 200000,
      initialAdvanceCompleted: true,
      securityDepositPoisha: 200000,
      securityDepositDate: "2026-12-01",
      securityDepositStatus: "held",
      status: "active",
      creditBalancePoisha: 0,
      createdAt: now,
      updatedAt: now,
    });
  });

  // Customer cannot forge a mismatched security_deposit payment amount or wrong doc ID
  await assertFails(
    aliceDb().collection("payments").doc(`dep_init_${ALICE_UID}`).set({
      userId: ALICE_UID,
      customerId: ALICE_UID,
      customerName: "Alice Rahman",
      billingMonth: "2026-12",
      amountPoisha: 500000,
      paymentMethod: "cash",
      paymentType: "security_deposit",
      paymentDate: "2026-12-01",
      status: "verified",
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(
    aliceDb().collection("payments").doc("dep_forged_custom").set({
      userId: ALICE_UID,
      customerId: ALICE_UID,
      customerName: "Alice Rahman",
      billingMonth: "2026-12",
      amountPoisha: 200000,
      paymentMethod: "cash",
      paymentType: "security_deposit",
      paymentDate: "2026-12-01",
      status: "verified",
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Valid backfill of payments/dep_init_{uid} matching customers/{uid} securityDepositPoisha succeeds
  await assertSucceeds(
    aliceDb().collection("payments").doc(`dep_init_${ALICE_UID}`).set({
      userId: ALICE_UID,
      customerId: ALICE_UID,
      customerName: "Alice Rahman",
      billingMonth: "2026-12",
      amountPoisha: 200000,
      paymentMethod: "cash",
      paymentType: "security_deposit",
      paymentDate: "2026-12-01",
      notes: "Initial security deposit (refundable)",
      status: "verified",
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Customer Cloudinary profileImageUrl and profileImagePublicId work on initial setup and self-update, reject invalid URLs and closed accounts", async () => {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("packages").doc("pkg_3_meals").set({
      name: "3 Meals Per Day",
      nameBn: "৩ বেলা প্যাকেজ",
      pricePoisha: 380000,
      mealsPerDay: 3,
      includedMeals: ["breakfast", "lunch", "dinner"],
      active: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("customers").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Alice Rahman",
      phone: "+8801711000000",
      packageId: "",
      packageName: "",
      packagePricePoisha: 0,
      joiningDate: "2026-12-10",
      mealStartingDate: "",
      initialAdvanceAmountPoisha: 0,
      initialAdvanceCompleted: false,
      status: "pending",
      creditBalancePoisha: 0,
      createdAt: now,
      updatedAt: now,
    });
  });

  // Initial setup with valid Cloudinary https profileImageUrl and profileImagePublicId succeeds
  const alice = aliceDb();
  const batchNow = new Date(Date.now() - 1000);
  const setupBatch = alice.batch();
  setupBatch.set(alice.collection("security_deposits").doc(ALICE_UID), {
    userId: ALICE_UID,
    customerId: ALICE_UID,
    customerName: "Alice Rahman",
    originalAmountPoisha: 200000,
    refundedAmountPoisha: 0,
    remainingAmountPoisha: 200000,
    depositDate: "2026-12-10",
    mealStartingDate: "2026-12-11",
    paymentMethod: "cash",
    status: "held",
    createdAt: batchNow,
    updatedAt: batchNow,
  });
  setupBatch.update(alice.collection("customers").doc(ALICE_UID), {
    packageId: "pkg_3_meals",
    packageName: "3 Meals Per Day",
    packagePricePoisha: 380000,
    mealsPerDay: 3,
    initialAdvanceAmountPoisha: 200000,
    mealStartingDate: "2026-12-11",
    initialAdvanceCompleted: true,
    securityDepositPoisha: 200000,
    securityDepositDate: "2026-12-10",
    securityDepositStatus: "held",
    profileImageUrl: "https://res.cloudinary.com/dvraggvuu/image/upload/v1734000000/mess_customer_profiles/profile_alice_1.jpg",
    profileImagePublicId: "mess_customer_profiles/profile_alice_1",
    profileImageUpdatedAt: batchNow,
    updatedAt: batchNow,
  });
  await assertSucceeds(setupBatch.commit());

  // Customer can update their own profile photo with valid Cloudinary https URL & unique publicId
  await assertSucceeds(
    aliceDb().collection("customers").doc(ALICE_UID).update({
      profileImageUrl: "https://res.cloudinary.com/dvraggvuu/image/upload/v1734000001/mess_customer_profiles/profile_alice_2.jpg",
      profileImagePublicId: "mess_customer_profiles/profile_alice_2",
      profileImageUpdatedAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Non-https URL is rejected
  await assertFails(
    aliceDb().collection("customers").doc(ALICE_UID).update({
      profileImageUrl: "http://res.cloudinary.com/dvraggvuu/image/upload/v1/mess_customer_profiles/alice.jpg",
      profileImagePublicId: "mess_customer_profiles/profile_alice_bad",
      profileImageUpdatedAt: new Date(Date.now() - 400),
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Bob cannot update Alice's photo
  await assertFails(
    bobDb().collection("customers").doc(ALICE_UID).update({
      profileImageUrl: "https://res.cloudinary.com/dvraggvuu/image/upload/v1734000002/mess_customer_profiles/hijack.jpg",
      profileImagePublicId: "mess_customer_profiles/hijack",
      profileImageUpdatedAt: new Date(Date.now() - 300),
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Closed customer cannot update profile photo
  await assertSucceeds(
    adminDb().collection("customers").doc(ALICE_UID).update({
      status: "closed",
      leavingDate: "2026-12-20",
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    aliceDb().collection("customers").doc(ALICE_UID).update({
      profileImageUrl: "https://res.cloudinary.com/dvraggvuu/image/upload/v1734000003/mess_customer_profiles/alice3.jpg",
      profileImagePublicId: "mess_customer_profiles/profile_alice_3",
      profileImageUpdatedAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Admin promotion enforces Root Owner only and Active customer status only across all 5 statuses", async () => {
  const now = new Date(Date.now() - 5000);
  const ACTIVE_UID = "cust_active_1";
  const PENDING_UID = "cust_pending_1";
  const INACTIVE_UID = "cust_inactive_1";
  const REJECTED_UID = "cust_rejected_1";
  const CLOSED_UID = "cust_closed_1";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const baseCust = {
      phone: "+8801711000100",
      packageId: "pkg_3_meals",
      packageName: "3 Meals Per Day",
      packagePricePoisha: 380000,
      joiningDate: "2026-12-01",
      creditBalancePoisha: 0,
      createdAt: now,
      updatedAt: now,
    };

    await db.collection("customers").doc(STAFF_ADMIN_UID).set({
      ...baseCust,
      userId: STAFF_ADMIN_UID,
      fullName: "Existing Staff Admin",
      status: "active",
    });
    await db.collection("admins").doc(STAFF_ADMIN_UID).set({
      uid: STAFF_ADMIN_UID,
      label: "Existing Staff Admin",
      addedBy: ADMIN_UID,
      createdAt: now,
    });

    await db.collection("customers").doc(ACTIVE_UID).set({
      ...baseCust,
      userId: ACTIVE_UID,
      fullName: "Active Customer",
      status: "active",
    });
    await db.collection("users").doc(ACTIVE_UID).set({
      userId: ACTIVE_UID,
      fullName: "Active Customer",
      role: "customer",
      language: "en",
      status: "active",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("customers").doc(PENDING_UID).set({
      ...baseCust,
      userId: PENDING_UID,
      fullName: "Pending Customer",
      packageId: "",
      packageName: "",
      packagePricePoisha: 0,
      status: "pending",
    });
    await db.collection("customers").doc(INACTIVE_UID).set({
      ...baseCust,
      userId: INACTIVE_UID,
      fullName: "Inactive Customer",
      status: "inactive",
    });
    await db.collection("customers").doc(REJECTED_UID).set({
      ...baseCust,
      userId: REJECTED_UID,
      fullName: "Rejected Customer",
      status: "rejected",
    });
    await db.collection("customers").doc(CLOSED_UID).set({
      ...baseCust,
      userId: CLOSED_UID,
      fullName: "Closed Customer",
      status: "closed",
    });
  });

  const promoTime = new Date(Date.now() - 500);

  // 1. Pending, Inactive, Rejected, Closed, and missing customers MUST fail even for Root Owner
  for (const [uid, label] of [
    [PENDING_UID, "Pending Customer"],
    [INACTIVE_UID, "Inactive Customer"],
    [REJECTED_UID, "Rejected Customer"],
    [CLOSED_UID, "Closed Customer"],
    ["non_existent_uid", "Missing Customer"],
  ]) {
    await assertFails(
      adminDb().collection("admins").doc(uid).set({
        uid,
        label,
        addedBy: ADMIN_UID,
        createdAt: promoTime,
      })
    );
  }

  // 2. Non-owner Staff Admin CANNOT promote even an Active customer (neither /admins nor /users.role)
  await assertFails(
    staffAdminDb().collection("admins").doc(ACTIVE_UID).set({
      uid: ACTIVE_UID,
      label: "Active Customer",
      addedBy: STAFF_ADMIN_UID,
      createdAt: promoTime,
    })
  );
  await assertFails(
    staffAdminDb().collection("users").doc(ACTIVE_UID).update({
      role: "admin",
      updatedAt: promoTime,
    })
  );

  // 3. Regular customer CANNOT promote self or anyone else
  await assertFails(
    testEnv.authenticatedContext(ACTIVE_UID).firestore().collection("admins").doc(ACTIVE_UID).set({
      uid: ACTIVE_UID,
      label: "Self Promote",
      addedBy: ACTIVE_UID,
      createdAt: promoTime,
    })
  );

  // 4. Root Owner CANNOT overwrite/create self inside /admins
  await assertFails(
    adminDb().collection("admins").doc(ADMIN_UID).set({
      uid: ADMIN_UID,
      label: "Owner Self",
      addedBy: ADMIN_UID,
      createdAt: promoTime,
    })
  );

  // 5. Root Owner CAN promote the Active customer
  await assertSucceeds(
    adminDb().collection("admins").doc(ACTIVE_UID).set({
      uid: ACTIVE_UID,
      label: "Active Customer",
      addedBy: ADMIN_UID,
      createdAt: promoTime,
    })
  );
  await assertSucceeds(
    adminDb().collection("users").doc(ACTIVE_UID).update({
      role: "admin",
      status: "active",
      updatedAt: promoTime,
    })
  );
});

test("Dual Billing Type System: onboarding, daily_itemized active without package, daily_bills CRUD & isolation, admin switch", async () => {
  const DAILY_UID = "daily_cust_1";
  const OTHER_DAILY_UID = "daily_cust_2";
  const PKG_UID = "pkg_cust_1";
  const CLOSED_DAILY_UID = "daily_cust_closed";

  const now = new Date(Date.now() - 1000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("packages").doc("pkg2").set({
      name: "2 Meals",
      nameBn: "২ বেলা",
      pricePoisha: 320000,
      mealsPerDay: 2,
      includedMeals: ["lunch", "dinner"],
      active: true,
      createdAt: now,
      updatedAt: now,
    });
    // Newly registered customer with unselected billingType
    await db.collection("customers").doc(DAILY_UID).set({
      userId: DAILY_UID,
      fullName: "Daily Member",
      phone: "01711111111",
      packageId: "",
      packageName: "",
      packagePricePoisha: 0,
      joiningDate: "2026-12-01",
      status: "pending",
      creditBalancePoisha: 0,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("customers").doc(OTHER_DAILY_UID).set({
      userId: OTHER_DAILY_UID,
      fullName: "Other Daily Member",
      phone: "01722222222",
      packageId: "",
      packageName: "",
      packagePricePoisha: 0,
      joiningDate: "2026-12-01",
      status: "active",
      billingType: "daily_itemized",
      initialAdvanceCompleted: true,
      creditBalancePoisha: 0,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("customers").doc(PKG_UID).set({
      userId: PKG_UID,
      fullName: "Package Member",
      phone: "01733333333",
      packageId: "pkg2",
      packageName: "2 Meals",
      packagePricePoisha: 320000,
      mealsPerDay: 2,
      joiningDate: "2026-12-01",
      status: "active",
      billingType: "monthly_package",
      initialAdvanceCompleted: true,
      creditBalancePoisha: 0,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("customers").doc(CLOSED_DAILY_UID).set({
      userId: CLOSED_DAILY_UID,
      fullName: "Closed Daily Member",
      phone: "01744444444",
      packageId: "",
      packageName: "",
      packagePricePoisha: 0,
      joiningDate: "2026-12-01",
      leavingDate: "2026-12-10",
      status: "closed",
      billingType: "daily_itemized",
      initialAdvanceCompleted: true,
      creditBalancePoisha: 0,
      createdAt: now,
      updatedAt: now,
    });
  });

  const t = new Date(Date.now() - 500);
  const dailyDb = testEnv.authenticatedContext(DAILY_UID).firestore();
  const otherDailyDb = testEnv.authenticatedContext(OTHER_DAILY_UID).firestore();
  const pkgDb = testEnv.authenticatedContext(PKG_UID).firestore();
  const closedDailyDb = testEnv.authenticatedContext(CLOSED_DAILY_UID).firestore();

  // 1. Customer selects billingType once during onboarding
  await assertSucceeds(
    dailyDb.collection("customers").doc(DAILY_UID).update({
      billingType: "daily_itemized",
      updatedAt: t,
    })
  );

  // 2. Customer CANNOT switch billingType once already selected!
  await assertFails(
    dailyDb.collection("customers").doc(DAILY_UID).update({
      billingType: "monthly_package",
      updatedAt: t,
    })
  );

  // 3. Daily customer completes initial security deposit setup WITHOUT a package
  const setupBatch = dailyDb.batch();
  setupBatch.set(dailyDb.collection("security_deposits").doc(DAILY_UID), {
    userId: DAILY_UID,
    customerId: DAILY_UID,
    customerName: "Daily Member",
    originalAmountPoisha: 200000,
    refundedAmountPoisha: 0,
    remainingAmountPoisha: 200000,
    depositDate: "2026-12-02",
    mealStartingDate: "2026-12-02",
    paymentMethod: "cash",
    status: "held",
    createdAt: t,
    updatedAt: t,
  });
  setupBatch.set(dailyDb.collection("payments").doc(`dep_init_${DAILY_UID}`), {
    userId: DAILY_UID,
    customerId: DAILY_UID,
    customerName: "Daily Member",
    billingMonth: "2026-12",
    amountPoisha: 200000,
    paymentMethod: "cash",
    paymentType: "security_deposit",
    paymentDate: "2026-12-02",
    status: "verified",
    createdAt: t,
    updatedAt: t,
  });
  setupBatch.update(dailyDb.collection("customers").doc(DAILY_UID), {
    packageId: "",
    packageName: "",
    packagePricePoisha: 0,
    initialAdvanceAmountPoisha: 200000,
    mealStartingDate: "2026-12-02",
    initialAdvanceCompleted: true,
    securityDepositPoisha: 200000,
    securityDepositDate: "2026-12-02",
    securityDepositStatus: "held",
    updatedAt: t,
  });
  await assertSucceeds(setupBatch.commit());

  // 4. Admin can activate daily_itemized customer without any package
  await assertSucceeds(
    adminDb().collection("customers").doc(DAILY_UID).update({
      status: "active",
      updatedAt: t,
    })
  );

  // 5. Active daily_itemized customer can create, update, and delete own daily bill
  const validBillPayload = {
    userId: DAILY_UID,
    customerId: DAILY_UID,
    customerName: "Daily Member",
    billingMonth: "2026-12",
    billDate: "2026-12-05",
    items: [
      {
        foodItemId: "item_1",
        foodName: "Chicken Curry",
        foodNameBn: "মুরগির তরকারি",
        quantity: 1,
        unitPricePoisha: 12000,
        subtotalPoisha: 12000,
        source: "catalog",
      },
      {
        foodName: "Dal & Rice",
        foodNameBn: "ডাল ও ভাত",
        quantity: 2,
        unitPricePoisha: 5000,
        subtotalPoisha: 10000,
        source: "custom",
      },
    ],
    itemCount: 2,
    grandTotalPoisha: 22000,
    note: "Lunch",
    status: "active",
    createdByUid: DAILY_UID,
    creatorRole: "customer",
    createdAt: t,
    updatedAt: t,
  };
  await assertSucceeds(
    dailyDb.collection("daily_bills").doc(`db_${DAILY_UID}_1`).set(validBillPayload)
  );
  await assertSucceeds(
    dailyDb.collection("daily_bills").doc(`db_${DAILY_UID}_1`).update({
      grandTotalPoisha: 25000,
      note: "Updated lunch",
      updatedAt: t,
    })
  );

  // 6. Another customer CANNOT read or modify DAILY_UID's daily bill
  await assertFails(
    otherDailyDb.collection("daily_bills").doc(`db_${DAILY_UID}_1`).get()
  );
  await assertFails(
    otherDailyDb.collection("daily_bills").doc(`db_${DAILY_UID}_1`).update({
      note: "Tampered",
      updatedAt: t,
    })
  );
  await assertFails(
    otherDailyDb.collection("daily_bills").doc(`db_${DAILY_UID}_1`).delete()
  );

  // 7. Monthly package customer CANNOT create daily_bills
  await assertFails(
    pkgDb.collection("daily_bills").doc(`db_${PKG_UID}_1`).set({
      ...validBillPayload,
      userId: PKG_UID,
      customerId: PKG_UID,
      customerName: "Package Member",
      createdByUid: PKG_UID,
    })
  );

  // 8. Closed daily customer is strictly read-only
  await assertFails(
    closedDailyDb.collection("daily_bills").doc(`db_${CLOSED_DAILY_UID}_1`).set({
      ...validBillPayload,
      userId: CLOSED_DAILY_UID,
      customerId: CLOSED_DAILY_UID,
      customerName: "Closed Daily Member",
      createdByUid: CLOSED_DAILY_UID,
    })
  );

  // 9. Daily itemized customer CANNOT submit absence requests or monthly extra food entries
  await assertFails(
    dailyDb.collection("absence_requests").doc("abs_daily_forbidden").set({
      userId: DAILY_UID,
      customerId: DAILY_UID,
      customerName: "Daily Member",
      billingMonth: "2026-12",
      startDate: "2026-12-06",
      endDate: "2026-12-06",
      daysCount: 1,
      absenceType: "full_day",
      mealsSkippedCount: 2,
      deductionPoisha: 0,
      status: "pending",
      createdAt: t,
      updatedAt: t,
    })
  );

  // 10. Customer can delete own active daily bill, and Admin can create/delete daily bills + switch billingType
  await assertSucceeds(
    dailyDb.collection("daily_bills").doc(`db_${DAILY_UID}_1`).delete()
  );
  await assertSucceeds(
    adminDb().collection("daily_bills").doc("db_admin_entry_1").set({
      ...validBillPayload,
      createdByUid: ADMIN_UID,
      creatorRole: "admin",
    })
  );
  await assertSucceeds(
    adminDb().collection("customers").doc(DAILY_UID).update({
      billingType: "monthly_package",
      billingTypeEffectiveDate: "2026-12-10",
      packageId: "pkg2",
      packageName: "2 Meals",
      packagePricePoisha: 320000,
      mealsPerDay: 2,
      updatedAt: t,
    })
  );
});

test("Security Deposit rejection by Admin and customer re-submission flow", async () => {
  const t = new Date(Date.now() - 2000);
  const RESUB_UID = "resub_cust_1";
  const admin = adminDb();
  const resubDb = testEnv
    .authenticatedContext(RESUB_UID, { email: "8801719991112@phone.messmanager.app", email_verified: false })
    .firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("packages").doc("pkg_2_meals").set({
      name: "2 Meals Per Day",
      nameBn: "২ বেলা",
      pricePoisha: 320000,
      mealsPerDay: 2,
      includedMeals: ["lunch", "dinner"],
      active: true,
      createdAt: t,
      updatedAt: t,
    });
    await ctx.firestore().collection("users").doc(RESUB_UID).set({
      userId: RESUB_UID,
      fullName: "Kamal Uddin",
      phone: "+8801719991112",
      role: "customer",
      status: "pending",
      language: "en",
      createdAt: t,
      updatedAt: t,
    });
    await ctx.firestore().collection("customers").doc(RESUB_UID).set({
      userId: RESUB_UID,
      fullName: "Kamal Uddin",
      phone: "+8801719991112",
      packageId: "pkg_2_meals",
      packageName: "2 Meals Per Day",
      packagePricePoisha: 320000,
      mealsPerDay: 2,
      joiningDate: "2026-12-10",
      mealStartingDate: "2026-12-11",
      initialAdvanceAmountPoisha: 200000,
      initialAdvanceCompleted: true,
      securityDepositPoisha: 200000,
      securityDepositDate: "2026-12-10",
      securityDepositStatus: "held",
      status: "pending",
      billingType: "monthly_package",
      depositRequestStatus: "pending",
      creditBalancePoisha: 0,
      createdAt: t,
      updatedAt: t,
    });
    await ctx.firestore().collection("security_deposits").doc(RESUB_UID).set({
      userId: RESUB_UID,
      customerId: RESUB_UID,
      customerName: "Kamal Uddin",
      originalAmountPoisha: 200000,
      refundedAmountPoisha: 0,
      remainingAmountPoisha: 200000,
      depositDate: "2026-12-10",
      mealStartingDate: "2026-12-11",
      paymentMethod: "cash",
      status: "held",
      approvalStatus: "pending",
      submissionCount: 1,
      createdAt: t,
      updatedAt: t,
    });
    await ctx.firestore().collection("payments").doc(`dep_init_${RESUB_UID}`).set({
      userId: RESUB_UID,
      customerId: RESUB_UID,
      customerName: "Kamal Uddin",
      billingMonth: "2026-12",
      amountPoisha: 200000,
      paymentMethod: "cash",
      paymentType: "security_deposit",
      paymentDate: "2026-12-10",
      status: "pending",
      createdAt: t,
      updatedAt: t,
    });
  });

  // 1. Admin rejects the Security Deposit request cleanly (matches AdminOperationsRepository.rejectSecurityDepositRequestAdmin)
  const rejectTime = new Date(Date.now() - 1200);
  const rejectBatch = admin.batch();
  rejectBatch.update(admin.collection("customers").doc(RESUB_UID), {
    status: "rejected",
    depositRequestStatus: "rejected",
    securityDepositReviewedBy: ADMIN_UID,
    securityDepositReviewedAt: rejectTime,
    securityDepositRejectionReason: "Incorrect payment reference",
    updatedAt: rejectTime,
  });
  rejectBatch.update(admin.collection("security_deposits").doc(RESUB_UID), {
    approvalStatus: "rejected",
    reviewedBy: ADMIN_UID,
    reviewedAt: rejectTime,
    rejectionReason: "Incorrect payment reference",
    notes: "Rejected: Incorrect payment reference",
    updatedAt: rejectTime,
  });
  rejectBatch.update(admin.collection("payments").doc(`dep_init_${RESUB_UID}`), {
    status: "rejected",
    verifiedBy: ADMIN_UID,
    notes: "Rejected Security Deposit (Incorrect payment reference)",
    updatedAt: rejectTime,
  });
  rejectBatch.update(admin.collection("users").doc(RESUB_UID), {
    status: "rejected",
    updatedAt: rejectTime,
  });
  await assertSucceeds(rejectBatch.commit());

  // 2. Rejected customer CANNOT directly self-approve/activate
  await assertFails(
    resubDb.collection("customers").doc(RESUB_UID).update({
      status: "active",
      depositRequestStatus: "approved",
      updatedAt: new Date(Date.now() - 900),
    })
  );

  // 3. Rejected customer CAN submit a NEW Security Deposit approval request (rejected -> pending)
  // Using set() without deleted keys matches FieldValue.delete() in MessRepository.resubmitSecurityDepositRequest
  const resubTime = new Date(Date.now() - 600);
  const resubBatch = resubDb.batch();
  resubBatch.set(resubDb.collection("customers").doc(RESUB_UID), {
    userId: RESUB_UID,
    fullName: "Kamal Uddin",
    phone: "+8801719991112",
    packageId: "",
    packageName: "",
    packagePricePoisha: 0,
    joiningDate: "2026-12-10",
    mealStartingDate: "2026-12-16",
    initialAdvanceAmountPoisha: 250000,
    initialAdvanceCompleted: true,
    securityDepositPoisha: 250000,
    securityDepositDate: "2026-12-15",
    securityDepositStatus: "held",
    status: "pending",
    billingType: "daily_itemized",
    depositRequestStatus: "pending",
    creditBalancePoisha: 0,
    createdAt: t,
    updatedAt: resubTime,
  });
  resubBatch.set(resubDb.collection("security_deposits").doc(RESUB_UID), {
    userId: RESUB_UID,
    customerId: RESUB_UID,
    customerName: "Kamal Uddin",
    originalAmountPoisha: 250000,
    refundedAmountPoisha: 0,
    remainingAmountPoisha: 250000,
    depositDate: "2026-12-15",
    mealStartingDate: "2026-12-16",
    paymentMethod: "bkash",
    transactionRef: "TRX9988",
    status: "held",
    approvalStatus: "pending",
    submissionCount: 2,
    notes: "Re-submitted Security Deposit #2",
    createdAt: t,
    updatedAt: resubTime,
  });
  resubBatch.set(resubDb.collection("payments").doc(`dep_resub_${RESUB_UID}_1`), {
    userId: RESUB_UID,
    customerId: RESUB_UID,
    customerName: "Kamal Uddin",
    billingMonth: "2026-12",
    amountPoisha: 250000,
    paymentMethod: "bkash",
    transactionRef: "TRX9988",
    paymentType: "security_deposit",
    paymentDate: "2026-12-15",
    status: "pending",
    createdAt: resubTime,
    updatedAt: resubTime,
  });
  resubBatch.update(resubDb.collection("users").doc(RESUB_UID), {
    status: "pending",
    updatedAt: resubTime,
  });
  await assertSucceeds(resubBatch.commit());

  // 4. Once back in pending status, customer CANNOT tamper with security_deposits again
  await assertFails(
    resubDb.collection("security_deposits").doc(RESUB_UID).update({
      originalAmountPoisha: 999999,
      remainingAmountPoisha: 999999,
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Phone-auth initial security deposit setup batch succeeds verbatim for monthly_package and daily_itemized", async () => {
  const now = new Date(Date.now() - 5000);
  const MONTHLY_UID = "phone_monthly_init_1";
  const DAILY_UID = "phone_daily_init_1";
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("packages").doc("pkg_3_meals").set({
      name: "3 Meals Per Day",
      nameBn: "৩ বেলা",
      pricePoisha: 380000,
      mealsPerDay: 3,
      includedMeals: ["breakfast", "lunch", "dinner"],
      active: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("customers").doc(MONTHLY_UID).set({
      userId: MONTHLY_UID,
      fullName: "Phone Monthly",
      phone: "+8801999999991",
      email: "",
      packageId: "",
      packageName: "",
      packagePricePoisha: 0,
      joiningDate: "2026-12-19",
      mealStartingDate: "",
      leavingDate: "",
      initialAdvanceAmountPoisha: 0,
      initialAdvanceCompleted: false,
      securityDepositPoisha: 0,
      securityDepositDate: "",
      securityDepositStatus: "held",
      securityDepositRefundedPoisha: 0,
      securityDepositRefundDate: "",
      status: "pending",
      billingType: "monthly_package",
      creditBalancePoisha: 0,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("customers").doc(DAILY_UID).set({
      userId: DAILY_UID,
      fullName: "Phone Daily",
      phone: "+8801999999992",
      email: "",
      packageId: "",
      packageName: "",
      packagePricePoisha: 0,
      joiningDate: "2026-12-19",
      mealStartingDate: "",
      leavingDate: "",
      initialAdvanceAmountPoisha: 0,
      initialAdvanceCompleted: false,
      securityDepositPoisha: 0,
      securityDepositDate: "",
      securityDepositStatus: "held",
      securityDepositRefundedPoisha: 0,
      securityDepositRefundDate: "",
      status: "pending",
      billingType: "",
      creditBalancePoisha: 0,
      createdAt: now,
      updatedAt: now,
    });
  });

  const batchNow = new Date(Date.now() - 1000);
  const monthlyDb = testEnv
    .authenticatedContext(MONTHLY_UID, { email: "8801999999991@phone.messmanager.app", email_verified: false })
    .firestore();
  const monthlyBatch = monthlyDb.batch();
  monthlyBatch.set(monthlyDb.collection("security_deposits").doc(MONTHLY_UID), {
    userId: MONTHLY_UID,
    customerId: MONTHLY_UID,
    customerName: "Phone Monthly",
    originalAmountPoisha: 200000,
    refundedAmountPoisha: 0,
    remainingAmountPoisha: 200000,
    depositDate: "2026-12-19",
    mealStartingDate: "2026-12-20",
    paymentMethod: "cash",
    status: "held",
    notes: "Initial Security Deposit / জামানত (Meal start: 20 Dec 2026)",
    approvalStatus: "pending",
    submissionCount: 1,
    createdAt: batchNow,
    updatedAt: batchNow,
  });
  monthlyBatch.set(monthlyDb.collection("payments").doc(`dep_init_${MONTHLY_UID}`), {
    userId: MONTHLY_UID,
    customerId: MONTHLY_UID,
    customerName: "Phone Monthly",
    billingMonth: "2026-12",
    amountPoisha: 200000,
    paymentMethod: "cash",
    paymentType: "security_deposit",
    paymentDate: "2026-12-19",
    notes: "Initial Security Deposit / জামানত (Meal start: 20 Dec 2026)",
    status: "pending",
    createdAt: batchNow,
    updatedAt: batchNow,
  });
  monthlyBatch.update(monthlyDb.collection("customers").doc(MONTHLY_UID), {
    profileImageUrl: "https://res.cloudinary.com/dvraggvuu/image/upload/v1/mess_customer_profiles/monthly.jpg",
    profileImagePublicId: "mess_customer_profiles/monthly",
    profileImageUpdatedAt: batchNow,
    packageId: "pkg_3_meals",
    packageName: "3 Meals Per Day",
    packagePricePoisha: 380000,
    mealsPerDay: 3,
    initialAdvanceAmountPoisha: 200000,
    mealStartingDate: "2026-12-20",
    initialAdvanceCompleted: true,
    securityDepositPoisha: 200000,
    securityDepositDate: "2026-12-19",
    securityDepositStatus: "held",
    depositRequestStatus: "pending",
    updatedAt: batchNow,
  });
  await assertSucceeds(monthlyBatch.commit());

  const dailyDb = testEnv
    .authenticatedContext(DAILY_UID, { email: "8801999999992@phone.messmanager.app", email_verified: false })
    .firestore();
  const dailyBatch = dailyDb.batch();
  dailyBatch.set(dailyDb.collection("security_deposits").doc(DAILY_UID), {
    userId: DAILY_UID,
    customerId: DAILY_UID,
    customerName: "Phone Daily",
    originalAmountPoisha: 200000,
    refundedAmountPoisha: 0,
    remainingAmountPoisha: 200000,
    depositDate: "2026-12-19",
    mealStartingDate: "2026-12-20",
    paymentMethod: "cash",
    status: "held",
    notes: "Initial Security Deposit / জামানত (Meal start: 20 Dec 2026)",
    approvalStatus: "pending",
    submissionCount: 1,
    createdAt: batchNow,
    updatedAt: batchNow,
  });
  dailyBatch.set(dailyDb.collection("payments").doc(`dep_init_${DAILY_UID}`), {
    userId: DAILY_UID,
    customerId: DAILY_UID,
    customerName: "Phone Daily",
    billingMonth: "2026-12",
    amountPoisha: 200000,
    paymentMethod: "cash",
    paymentType: "security_deposit",
    paymentDate: "2026-12-19",
    notes: "Initial Security Deposit / জামানত (Meal start: 20 Dec 2026)",
    status: "pending",
    createdAt: batchNow,
    updatedAt: batchNow,
  });
  dailyBatch.update(dailyDb.collection("customers").doc(DAILY_UID), {
    profileImageUrl: "https://res.cloudinary.com/dvraggvuu/image/upload/v1/mess_customer_profiles/daily.jpg",
    profileImagePublicId: "mess_customer_profiles/daily",
    profileImageUpdatedAt: batchNow,
    packageId: "",
    packageName: "",
    packagePricePoisha: 0,
    initialAdvanceAmountPoisha: 200000,
    mealStartingDate: "2026-12-20",
    initialAdvanceCompleted: true,
    securityDepositPoisha: 200000,
    securityDepositDate: "2026-12-19",
    securityDepositStatus: "held",
    depositRequestStatus: "pending",
    billingType: "daily_itemized",
    updatedAt: batchNow,
  });
  await assertSucceeds(dailyBatch.commit());
});

test("Customer-isolated recentCustomItems subcollection enforces owner/admin access, validation, and immutability", async () => {
  const now = new Date(Date.now() - 5000);
  const later = new Date(Date.now() - 1000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("customers").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Alice Rahman",
      phone: "+8801711000000",
      packageId: "pkg_3_meals",
      packageName: "3 Meals Per Day",
      packagePricePoisha: 380000,
      joiningDate: "2026-12-01",
      status: "active",
      creditBalancePoisha: 0,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("customers").doc(BOB_UID).set({
      userId: BOB_UID,
      fullName: "Bob Hasan",
      phone: "+8801811000000",
      packageId: "",
      packageName: "",
      packagePricePoisha: 0,
      billingType: "daily_itemized",
      joiningDate: "2026-12-01",
      status: "active",
      creditBalancePoisha: 0,
      createdAt: now,
      updatedAt: now,
    });
  });

  const itemId = "rc_a1b2c3d4e5f6a1b2c3d4e5f6";
  const aliceItems = aliceDb().collection("customers").doc(ALICE_UID).collection("recentCustomItems");
  const bobItemsAsBob = bobDb().collection("customers").doc(ALICE_UID).collection("recentCustomItems");
  const unauthItems = testEnv.unauthenticatedContext().firestore().collection("customers").doc(ALICE_UID).collection("recentCustomItems");
  const adminAliceItems = adminDb().collection("customers").doc(ALICE_UID).collection("recentCustomItems");

  // Unauthenticated access denied
  await assertFails(unauthItems.get());
  await assertFails(unauthItems.doc(itemId).get());

  // Wrong customerUid rejected even for Alice
  await assertFails(
    aliceItems.doc(itemId).set({
      customerUid: BOB_UID,
      name: "Chicken Curry",
      nameBn: "মুরগির তরকারি",
      unitPricePoisha: 12000,
      lastQuantity: 1,
      mealType: "lunch",
      useCount: 1,
      createdAt: now,
      lastUsedAt: now,
      updatedAt: now,
    })
  );

  // Invalid price / invalid mealType rejected
  await assertFails(
    aliceItems.doc(itemId).set({
      customerUid: ALICE_UID,
      name: "Chicken Curry",
      nameBn: "মুরগির তরকারি",
      unitPricePoisha: 0,
      lastQuantity: 1,
      useCount: 1,
      createdAt: now,
      lastUsedAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceItems.doc(itemId).set({
      customerUid: ALICE_UID,
      name: "Chicken Curry",
      nameBn: "মুরগির তরকারি",
      unitPricePoisha: 12000,
      lastQuantity: 1,
      mealType: "snack",
      useCount: 1,
      createdAt: now,
      lastUsedAt: now,
      updatedAt: now,
    })
  );

  // Alice can create, get, and list her own recentCustomItems
  await assertSucceeds(
    aliceItems.doc(itemId).set({
      customerUid: ALICE_UID,
      name: "Chicken Curry",
      nameBn: "মুরগির তরকারি",
      unitPricePoisha: 12000,
      lastQuantity: 1,
      mealType: "lunch",
      useCount: 1,
      createdAt: now,
      lastUsedAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceItems.doc(itemId).get());
  await assertSucceeds(aliceItems.get());

  // Alice can update her own item preserving createdAt & customerUid
  await assertSucceeds(
    aliceItems.doc(itemId).update({
      lastQuantity: 2,
      useCount: 2,
      lastUsedAt: later,
      updatedAt: later,
    })
  );

  // Immutable createdAt and customerUid cannot be altered on update
  await assertFails(
    aliceItems.doc(itemId).update({
      createdAt: later,
      updatedAt: later,
    })
  );
  await assertFails(
    aliceItems.doc(itemId).update({
      customerUid: BOB_UID,
      updatedAt: later,
    })
  );

  // Bob is strictly blocked from reading, listing, creating, updating, or deleting Alice's recentCustomItems
  await assertFails(bobItemsAsBob.doc(itemId).get());
  await assertFails(bobItemsAsBob.get());
  await assertFails(
    bobItemsAsBob.doc("rc_bob_intrude_000000000001").set({
      customerUid: ALICE_UID,
      name: "Intrude Item",
      nameBn: "Intrude Item",
      unitPricePoisha: 5000,
      lastQuantity: 1,
      useCount: 1,
      createdAt: now,
      lastUsedAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    bobItemsAsBob.doc(itemId).update({
      lastQuantity: 5,
      updatedAt: later,
    })
  );
  await assertFails(bobItemsAsBob.doc(itemId).delete());

  // Admin can read, create, and update Alice's recentCustomItems scoped strictly to ALICE_UID
  await assertSucceeds(adminAliceItems.get());
  await assertSucceeds(
    adminAliceItems.doc("rc_admin_for_alice_0000001").set({
      customerUid: ALICE_UID,
      name: "Paratha",
      nameBn: "পরোটা",
      unitPricePoisha: 2000,
      lastQuantity: 3,
      mealType: "breakfast",
      useCount: 1,
      createdAt: now,
      lastUsedAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminAliceItems.doc("rc_admin_for_alice_0000001").update({
      useCount: 2,
      lastUsedAt: later,
      updatedAt: later,
    })
  );

  // Admin cannot write Bob's customerUid inside Alice's subcollection
  await assertFails(
    adminAliceItems.doc("rc_admin_mismatch_0000001").set({
      customerUid: BOB_UID,
      name: "Wrong Owner",
      nameBn: "Wrong Owner",
      unitPricePoisha: 3000,
      lastQuantity: 1,
      useCount: 1,
      createdAt: now,
      lastUsedAt: now,
      updatedAt: now,
    })
  );

  // Alice can delete her own item
  await assertSucceeds(aliceItems.doc(itemId).delete());
});






