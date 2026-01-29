package com.personal.personalfinance.service;

import com.personal.personalfinance.entity.SpendCategory;
import com.personal.personalfinance.entity.Transaction;
import com.personal.personalfinance.repository.CategoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Rule-Based Categorization Service v4.0
 *
 * Matches FRONTEND CATEGORY NAMES exactly.
 * All related keywords map to ONE standard category.
 */
@Service
@RequiredArgsConstructor
public class RuleBasedCategorizationService {

    private final CategoryRepository categoryRepository;

    // ═══════════════════════════════════════════════════════════════
    // STANDARD CATEGORIES (Matching Frontend Exactly)
    // ═══════════════════════════════════════════════════════════════

    public static final String CAT_FINANCE_BANKING = "Finance & Banking";
    public static final String CAT_FOOD_DINING = "Food & Dining";
    public static final String CAT_SHOPPING_RETAIL = "Shopping & Retail";
    public static final String CAT_TRANSPORTATION = "Transportation";
    public static final String CAT_HEALTH_MEDICAL = "Health & Medical";
    public static final String CAT_ENTERTAINMENT_FUN = "Entertainment & Fun";
    public static final String CAT_HOME_UTILITIES = "Home & Utilities";
    public static final String CAT_EDUCATION_WORK = "Education & Work";
    public static final String CAT_TRAVEL_VACATION = "Travel & Vacation";
    public static final String CAT_GROCERY_ESSENTIALS = "Grocery & Essentials";
    public static final String CAT_INVESTMENT_SAVINGS = "Investment & Savings";
    public static final String CAT_INCOME_SALARY = "Income & Salary";
    public static final String CAT_INSURANCE_PROTECTION = "Insurance & Protection";
    public static final String CAT_PERSONAL_CARE = "Personal Care & Grooming";
    public static final String CAT_EMI_LOANS = "EMI & Loans";
    public static final String CAT_SUBSCRIPTIONS = "Subscriptions & Memberships";
    public static final String CAT_GIFTS_DONATIONS = "Gifts & Donations";
    public static final String CAT_KIDS_FAMILY = "Kids & Family";
    public static final String CAT_PETS_ANIMALS = "Pets & Animals";
    public static final String CAT_TRANSFERS = "Transfer & Payments";
    public static final String CAT_CHARGES_FEES = "Charges & Fees";
    public static final String CAT_ELECTRICITY_BILL = "Electricity Bill";
    public static final String CAT_RECHARGE = "Recharge";
    public static final String CAT_RENT = "Rent";

    // All standard categories list
    public static final List<String> STANDARD_CATEGORIES = List.of(
        CAT_FINANCE_BANKING, CAT_FOOD_DINING, CAT_SHOPPING_RETAIL, CAT_TRANSPORTATION,
        CAT_HEALTH_MEDICAL, CAT_ENTERTAINMENT_FUN, CAT_HOME_UTILITIES, CAT_EDUCATION_WORK,
        CAT_TRAVEL_VACATION, CAT_GROCERY_ESSENTIALS, CAT_INVESTMENT_SAVINGS, CAT_INCOME_SALARY,
        CAT_INSURANCE_PROTECTION, CAT_PERSONAL_CARE, CAT_EMI_LOANS, CAT_SUBSCRIPTIONS,
        CAT_GIFTS_DONATIONS, CAT_KIDS_FAMILY, CAT_PETS_ANIMALS, CAT_TRANSFERS, CAT_CHARGES_FEES,
        CAT_ELECTRICITY_BILL, CAT_RECHARGE, CAT_RENT
    );

    // ═══════════════════════════════════════════════════════════════
    // KEYWORD → STANDARD CATEGORY MAPPING
    // ═══════════════════════════════════════════════════════════════

    private static final Map<String, String> KEYWORD_TO_CATEGORY = new HashMap<>();

    static {
        // ─────────────────────────────────────────────────────────────
        // TRANSPORTATION - Petrol, Cab, Auto, Metro, Toll, Parking
        // ─────────────────────────────────────────────────────────────
        for (String kw : List.of(
            // Fuel & Petrol
            "petrol", "diesel", "fuel", "petroleum", "cng", "ev charging", "ev charge",
            "iocl", "hpcl", "bpcl", "indian oil", "bharat petroleum",
            "hindustan petroleum", "shell", "nayara", "petrol pump", "filling station",
            // Cab & Ride
            "uber", "ola", "rapido", "namma yatri", "blusmart", "meru", "jugnoo",
            "auto", "taxi", "cab", "ride", "rickshaw", "tuk tuk",
            // Metro & Bus
            "metro", "dmrc", "bmrc", "hmrl", "cmrl", "mmrc", "lmrc", "nmrc",
            "bus", "volvo", "redbus", "abhibus", "ksrtc", "upsrtc", "msrtc", "apsrtc",
            // Toll & Parking
            "toll", "fastag", "nhai", "parking", "park+", "parkplus",
            // General
            "transport", "commute", "commuting"
        )) {
            KEYWORD_TO_CATEGORY.put(kw, CAT_TRANSPORTATION);
        }

        // ─────────────────────────────────────────────────────────────
        // FOOD & DINING - Delivery, Restaurants, Cafes
        // ─────────────────────────────────────────────────────────────
        for (String kw : List.of(
            // Food Delivery
            "swiggy", "zomato", "eatsure", "box8", "faasos", "behrouz", "eatfit",
            "dunzo food", "uber eats", "foodpanda",
            // Fast Food Chains
            "dominos", "domino", "pizzahut", "pizza hut", "mcdonalds", "mcd",
            "burger king", "burgerking", "kfc", "subway", "taco bell", "wendys",
            // Cafes
            "starbucks", "ccd", "cafe coffee day", "barista", "chaayos", "chai point",
            "blue tokai", "third wave", "costa coffee",
            // Indian Food
            "haldirams", "bikanervala", "biryani", "sagar ratna", "saravana bhavan",
            "paradise", "behrouz biryani", "moti mahal", "punjabi",
            // Restaurants
            "restaurant", "cafe", "food", "dining", "lunch", "dinner", "breakfast",
            "snack", "meal", "eatery", "dhaba", "hotel food", "canteen", "mess"
        )) {
            KEYWORD_TO_CATEGORY.put(kw, CAT_FOOD_DINING);
        }

        // ─────────────────────────────────────────────────────────────
        // SHOPPING & RETAIL - E-commerce, Retail
        // ─────────────────────────────────────────────────────────────
        for (String kw : List.of(
            // E-commerce Giants
            "amazon", "flipkart", "myntra", "ajio", "meesho", "snapdeal",
            "nykaa", "tatacliq", "tata cliq", "jiomart", "reliance digital",
            "croma", "vijay sales", "poorvika",
            // Fashion
            "h&m", "zara", "uniqlo", "westside", "pantaloons", "shoppers stop",
            "lifestyle", "max fashion", "fbb", "central", "brand factory",
            // Electronics
            "mobile", "phone", "laptop", "electronics", "gadget",
            // Others
            "decathlon", "ikea", "pepperfry", "urban ladder", "lenskart",
            "titan", "tanishq", "kalyan jewellers", "malabar gold",
            "shop", "store", "mall", "retail", "purchase", "shopping", "buy",
            "market", "bazaar"
        )) {
            KEYWORD_TO_CATEGORY.put(kw, CAT_SHOPPING_RETAIL);
        }

        // ─────────────────────────────────────────────────────────────
        // HOME & UTILITIES - Electricity, Gas, Water, Internet
        // ─────────────────────────────────────────────────────────────
        for (String kw : List.of(
            // Electricity
            "electricity", "electric", "power", "bescom", "bses", "tpddl",
            "msedcl", "tneb", "apspdcl", "wbsedcl", "cesc", "jseb", "uppcl",
            "dgvcl", "mgvcl", "torrent power", "adani power",
            // Gas
            "gas bill", "png", "lpg", "indane", "bharat gas", "hp gas",
            "mahanagar gas", "mgl", "igl", "adani gas", "gail",
            // Water
            "water bill", "water board", "jal board", "bwssb", "mcgm water",
            // Internet & Broadband
            "broadband", "internet", "wifi", "fiber", "act fibernet",
            "hathway", "tikona", "you broadband", "spectra",
            // DTH & Cable
            "tata sky", "dish tv", "d2h", "sun direct", "airtel dth",
            // Mobile Recharge
            "airtel", "jio", "vi", "vodafone", "idea", "bsnl", "mtnl",
            "recharge", "postpaid", "prepaid",
            // General
            "bill", "utility", "utilities"
        )) {
            KEYWORD_TO_CATEGORY.put(kw, CAT_HOME_UTILITIES);
        }

        // ─────────────────────────────────────────────────────────────
        // ENTERTAINMENT & FUN - OTT, Movies, Games
        // ─────────────────────────────────────────────────────────────
        for (String kw : List.of(
            // OTT Platforms
            "netflix", "hotstar", "disney", "prime video", "amazon prime",
            "zee5", "sonyliv", "sony liv", "jiocinema", "jio cinema", "voot",
            "mx player", "alt balaji", "eros now", "lionsgate", "mubi",
            "apple tv", "discovery", "curiosity stream",
            // Music
            "spotify", "gaana", "wynk", "jio saavn", "amazon music",
            "youtube music", "apple music", "soundcloud",
            // Gaming
            "steam", "playstation", "xbox", "nintendo", "epic games",
            "pubg", "valorant", "gaming", "game",
            // Movies & Events
            "bookmyshow", "paytm insider", "pvr", "inox", "cinepolis",
            "carnival", "movie", "cinema", "theatre", "theater", "multiplex",
            "concert", "event", "show",
            // General
            "entertainment", "fun", "party", "club", "bar", "pub", "streaming", "ott"
        )) {
            KEYWORD_TO_CATEGORY.put(kw, CAT_ENTERTAINMENT_FUN);
        }

        // ─────────────────────────────────────────────────────────────
        // HEALTH & MEDICAL - Hospital, Pharmacy, Gym
        // ─────────────────────────────────────────────────────────────
        for (String kw : List.of(
            // Pharmacies
            "apollo pharmacy", "netmeds", "1mg", "pharmeasy", "medplus",
            "wellness forever", "frank ross", "guardian pharmacy",
            "pharmacy", "medicine", "medical store",
            // Hospitals
            "hospital", "clinic", "healthcare", "medical", "medanta",
            "fortis", "max healthcare", "narayana", "manipal", "aster",
            "cloudnine", "rainbow", "care hospitals", "yashoda", "kims",
            "aiims", "apollo hospital",
            // Lab & Diagnostics
            "thyrocare", "metropolis", "dr lal", "srl", "pathology",
            "diagnostics", "lab test", "blood test", "health checkup",
            // Doctors
            "doctor", "consultation", "practo", "docsapp", "lybrate",
            "mfine", "tata health", "bajaj health",
            // Fitness
            "gym", "fitness", "cultfit", "curefit", "gold gym", "anytime fitness",
            "yoga", "crossfit", "workout",
            // General
            "health", "wellness", "treatment"
        )) {
            KEYWORD_TO_CATEGORY.put(kw, CAT_HEALTH_MEDICAL);
        }

        // ─────────────────────────────────────────────────────────────
        // GROCERY & ESSENTIALS - Supermarket, Quick Commerce
        // ─────────────────────────────────────────────────────────────
        for (String kw : List.of(
            // Quick Commerce
            "blinkit", "zepto", "instamart", "swiggy instamart", "bigbasket",
            "bb now", "dunzo", "flipkart quick", "jiomart express",
            // Supermarkets
            "dmart", "d-mart", "big bazaar", "reliance fresh", "reliance smart",
            "more supermarket", "star bazaar", "spar", "nature basket",
            "easy day", "hypercity", "spencers", "metro cash",
            // Fresh & Organic
            "organic", "farm fresh", "country delight", "milkbasket",
            "supr daily", "licious", "freshtohome", "zappfresh",
            // General
            "grocery", "groceries", "supermarket", "vegetable", "fruits",
            "provisions", "daily needs", "essentials", "kirana", "ration"
        )) {
            KEYWORD_TO_CATEGORY.put(kw, CAT_GROCERY_ESSENTIALS);
        }

        // ─────────────────────────────────────────────────────────────
        // TRAVEL & VACATION - Flights, Trains, Hotels
        // ─────────────────────────────────────────────────────────────
        for (String kw : List.of(
            // Airlines
            "indigo", "spicejet", "air india", "vistara", "akasa", "goair",
            "airindia", "flight", "airline", "airways", "aviation",
            // Trains
            "irctc", "railway", "train", "tatkal", "railyatri",
            // Hotels & Stays
            "oyo", "treebo", "fabhotels", "zostel", "hostelworld",
            "hotel", "resort", "villa", "homestay",
            "airbnb", "booking.com", "agoda", "trivago",
            // Travel Booking
            "makemytrip", "goibibo", "cleartrip", "yatra", "ixigo",
            "easemytrip", "via", "happyeasygo",
            // Visa & Passport
            "visa", "passport", "embassy", "vfs", "immigration",
            // General
            "travel", "trip", "vacation", "holiday", "tour", "tourism"
        )) {
            KEYWORD_TO_CATEGORY.put(kw, CAT_TRAVEL_VACATION);
        }

        // ─────────────────────────────────────────────────────────────
        // INVESTMENT & SAVINGS - Mutual Funds, Stocks, FD
        // ─────────────────────────────────────────────────────────────
        for (String kw : List.of(
            // Mutual Funds & Apps
            "sip", "mutual fund", "mf", "zerodha", "groww", "kuvera",
            "paytm money", "et money", "coin", "upstox", "angel one",
            "5paisa", "icicidirect", "hdfc securities", "kotak securities",
            "motilal oswal", "sharekhan",
            // Stocks
            "stock", "share", "equity", "nse", "bse", "demat",
            "trading", "intraday", "delivery",
            // Fixed Income
            "fd", "fixed deposit", "rd", "recurring deposit",
            "ppf", "epf", "nps", "nsc", "kvp", "bonds", "gilt",
            // Crypto
            "crypto", "bitcoin", "wazirx", "coinswitch", "coindcx", "zebpay",
            // General
            "investment", "invest", "portfolio", "wealth", "savings"
        )) {
            KEYWORD_TO_CATEGORY.put(kw, CAT_INVESTMENT_SAVINGS);
        }

        // ─────────────────────────────────────────────────────────────
        // INCOME & SALARY
        // ─────────────────────────────────────────────────────────────
        for (String kw : List.of(
            "salary", "payroll", "wages", "stipend", "bonus", "incentive",
            "commission", "freelance", "consulting", "professional fees",
            "honorarium", "income", "earning", "credit salary"
        )) {
            KEYWORD_TO_CATEGORY.put(kw, CAT_INCOME_SALARY);
        }

        // ─────────────────────────────────────────────────────────────
        // INSURANCE & PROTECTION
        // ─────────────────────────────────────────────────────────────
        for (String kw : List.of(
            "lic", "life insurance", "hdfc life", "icici prudential", "sbi life",
            "max life", "tata aia", "bajaj allianz", "kotak life",
            "health insurance", "star health", "care health", "niva bupa",
            "motor insurance", "car insurance", "bike insurance",
            "travel insurance", "term insurance", "term plan",
            "policy", "premium", "insurance", "claim"
        )) {
            KEYWORD_TO_CATEGORY.put(kw, CAT_INSURANCE_PROTECTION);
        }

        // ─────────────────────────────────────────────────────────────
        // EDUCATION & WORK
        // ─────────────────────────────────────────────────────────────
        for (String kw : List.of(
            // Schools & Colleges
            "school", "college", "university", "tuition", "fees",
            "coaching", "classes", "academy", "institute",
            // Online Learning
            "coursera", "udemy", "skillshare", "linkedin learning",
            "unacademy", "byjus", "vedantu", "toppr", "doubtnut",
            "upgrad", "simplilearn", "edureka", "pluralsight",
            "whitehat", "coding ninjas", "scaler", "masai",
            // Books & Stationery
            "book", "books", "stationery", "notebook", "pen", "pencil",
            // Work
            "office", "work", "business", "professional", "conference",
            // General
            "education", "course", "learning", "study", "exam", "certification"
        )) {
            KEYWORD_TO_CATEGORY.put(kw, CAT_EDUCATION_WORK);
        }

        // ─────────────────────────────────────────────────────────────
        // PERSONAL CARE & GROOMING
        // ─────────────────────────────────────────────────────────────
        for (String kw : List.of(
            "salon", "spa", "parlour", "parlor", "haircut", "grooming",
            "urban company", "urbanclap", "yes madam", "looks salon",
            "jawed habib", "naturals", "lakme salon", "vlcc", "kaya",
            "beauty", "cosmetics", "skincare", "makeup", "facial",
            "massage", "manicure", "pedicure", "waxing", "threading",
            "barber", "hairdresser", "personal care"
        )) {
            KEYWORD_TO_CATEGORY.put(kw, CAT_PERSONAL_CARE);
        }

        // ─────────────────────────────────────────────────────────────
        // EMI & LOANS
        // ─────────────────────────────────────────────────────────────
        for (String kw : List.of(
            "emi", "loan", "home loan", "car loan", "personal loan",
            "education loan", "gold loan", "vehicle loan", "two wheeler loan",
            "equated monthly", "loan repayment", "bajaj finserv", "hdfc loan",
            "icici loan", "sbi loan", "axis loan", "tata capital",
            "credit line", "overdraft"
        )) {
            KEYWORD_TO_CATEGORY.put(kw, CAT_EMI_LOANS);
        }

        // ─────────────────────────────────────────────────────────────
        // SUBSCRIPTIONS & MEMBERSHIPS
        // ─────────────────────────────────────────────────────────────
        for (String kw : List.of(
            "subscription", "membership", "annual fee", "yearly",
            "amazon prime", "flipkart plus", "zomato pro", "swiggy one",
            "cult pass", "gym membership", "club membership",
            "magazine", "newspaper", "linkedin premium", "youtube premium",
            "apple one", "google one", "microsoft 365", "adobe"
        )) {
            KEYWORD_TO_CATEGORY.put(kw, CAT_SUBSCRIPTIONS);
        }

        // ─────────────────────────────────────────────────────────────
        // GIFTS & DONATIONS
        // ─────────────────────────────────────────────────────────────
        for (String kw : List.of(
            "gift", "present", "donation", "charity", "ngo",
            "tithe", "temple", "church", "mosque", "gurudwara",
            "fundraiser", "crowdfunding", "ketto", "milaap", "give india",
            "wedding gift", "birthday gift", "anniversary"
        )) {
            KEYWORD_TO_CATEGORY.put(kw, CAT_GIFTS_DONATIONS);
        }

        // ─────────────────────────────────────────────────────────────
        // KIDS & FAMILY
        // ─────────────────────────────────────────────────────────────
        for (String kw : List.of(
            "kids", "baby", "child", "children", "infant", "toddler",
            "toy", "toys", "diaper", "pampers", "huggies", "mamy poko",
            "baby food", "formula", "nestle cerelac",
            "firstcry", "hopscotch", "babyhug", "mothercare",
            "school fees", "daycare", "creche", "playschool",
            "family", "parenting"
        )) {
            KEYWORD_TO_CATEGORY.put(kw, CAT_KIDS_FAMILY);
        }

        // ─────────────────────────────────────────────────────────────
        // PETS & ANIMALS
        // ─────────────────────────────────────────────────────────────
        for (String kw : List.of(
            "pet", "pets", "dog", "cat", "puppy", "kitten",
            "pet food", "pedigree", "whiskas", "drools", "royal canin",
            "vet", "veterinary", "animal hospital", "pet clinic",
            "petshop", "pet store", "supertails", "heads up for tails",
            "pet grooming", "dog walking", "pet boarding"
        )) {
            KEYWORD_TO_CATEGORY.put(kw, CAT_PETS_ANIMALS);
        }

        // ─────────────────────────────────────────────────────────────
        // FINANCE & BANKING
        // ─────────────────────────────────────────────────────────────
        for (String kw : List.of(
            "bank", "atm", "atm withdrawal", "cash withdrawal",
            "locker", "safe deposit", "bank charges", "minimum balance",
            "account", "current account", "savings account",
            "credit card", "debit card", "card payment",
            "forex", "currency exchange", "remittance",
            "paytm", "phonepe", "gpay", "google pay", "upi",
            "wallet", "mobikwik", "freecharge"
        )) {
            KEYWORD_TO_CATEGORY.put(kw, CAT_FINANCE_BANKING);
        }

        // ─────────────────────────────────────────────────────────────
        // TRANSFER & PAYMENTS
        // ─────────────────────────────────────────────────────────────
        for (String kw : List.of(
            "transfer", "neft", "rtgs", "imps", "fund transfer",
            "sent to", "received from", "payment to", "payment from",
            "money transfer", "wire transfer"
        )) {
            KEYWORD_TO_CATEGORY.put(kw, CAT_TRANSFERS);
        }

        // ─────────────────────────────────────────────────────────────
        // CHARGES & FEES
        // ─────────────────────────────────────────────────────────────
        for (String kw : List.of(
            "charges", "charge", "fee", "fees", "service charge",
            "bank charge", "maintenance charge", "gst", "tax",
            "penalty", "fine", "late fee", "convenience fee",
            "processing fee", "transaction fee", "sms charges"
        )) {
            KEYWORD_TO_CATEGORY.put(kw, CAT_CHARGES_FEES);
        }

        // ─────────────────────────────────────────────────────────────
        // ELECTRICITY BILL
        // ─────────────────────────────────────────────────────────────
        for (String kw : List.of(
            "electricity", "electric", "power", "electricity bill", "electric bill",
            "bescom", "bses", "tpddl", "msedcl", "tneb", "apspdcl", "wbsedcl",
            "cesc", "jseb", "uppcl", "dgvcl", "mgvcl", "torrent power", "adani power",
            "power bill", "eb bill", "current bill"
        )) {
            KEYWORD_TO_CATEGORY.put(kw, CAT_ELECTRICITY_BILL);
        }

        // ─────────────────────────────────────────────────────────────
        // RECHARGE
        // ─────────────────────────────────────────────────────────────
        for (String kw : List.of(
            "recharge", "mobile recharge", "prepaid", "postpaid", "prepaid recharge",
            "airtel recharge", "jio recharge", "vi recharge", "vodafone recharge",
            "bsnl recharge", "idea recharge", "dth recharge", "tata sky recharge",
            "dish tv recharge", "d2h recharge", "data pack", "data recharge",
            "talktime", "top up", "topup"
        )) {
            KEYWORD_TO_CATEGORY.put(kw, CAT_RECHARGE);
        }

        // ─────────────────────────────────────────────────────────────
        // RENT
        // ─────────────────────────────────────────────────────────────
        for (String kw : List.of(
            "rent", "house rent", "room rent", "flat rent", "apartment rent",
            "monthly rent", "rental", "pg rent", "hostel rent", "office rent",
            "shop rent", "godown rent", "warehouse rent", "rent payment",
            "landlord", "tenant", "lease"
        )) {
            KEYWORD_TO_CATEGORY.put(kw, CAT_RENT);
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // MAIN CATEGORIZATION LOGIC
    // ═══════════════════════════════════════════════════════════════

    public record RuleMatchResult(
        String standardCategory,
        String matchedKeyword,
        int confidence,
        String matchType
    ) {}

    public Optional<RuleMatchResult> categorize(Transaction transaction, Long userId) {
        if (transaction == null || userId == null) {
            return Optional.empty();
        }

        String description = buildDescription(transaction);
        String normalizedDesc = normalizeText(description);

        System.out.println("\n[RuleEngine v4] ════════════════════════════════════");
        System.out.println("[RuleEngine v4] Input: " + truncate(description, 55));

        String matchedKeyword = null;
        String standardCategory = null;

        for (Map.Entry<String, String> entry : KEYWORD_TO_CATEGORY.entrySet()) {
            String keyword = entry.getKey();
            if (normalizedDesc.contains(keyword)) {
                if (matchedKeyword == null || keyword.length() > matchedKeyword.length()) {
                    matchedKeyword = keyword;
                    standardCategory = entry.getValue();
                }
            }
        }

        if (matchedKeyword == null) {
            System.out.println("[RuleEngine v4] ❌ No keyword matched");
            System.out.println("[RuleEngine v4] ════════════════════════════════════\n");
            return Optional.empty();
        }

        System.out.println("[RuleEngine v4] ✅ Keyword: '" + matchedKeyword + "' → '" + standardCategory + "'");
        System.out.println("[RuleEngine v4] ════════════════════════════════════\n");

        return Optional.of(new RuleMatchResult(standardCategory, matchedKeyword, 90, "KEYWORD_MATCH"));
    }

    public boolean applyCategory(Transaction transaction, RuleMatchResult match, Long userId) {
        if (match == null || userId == null) return false;

        SpendCategory userCategory = findUserCategoryByStandardName(userId, match.standardCategory());

        if (userCategory != null) {
            transaction.setCategory(userCategory);
            transaction.setAutoCategorized(true);
            transaction.setCategorizationKeyword("RULE:" + match.matchedKeyword() + "→" + match.standardCategory());
            System.out.println("[RuleEngine v4] Applied: " + userCategory.getName());
            return true;
        }

        System.out.println("[RuleEngine v4] User doesn't have '" + match.standardCategory() + "' category");
        return false;
    }

    private SpendCategory findUserCategoryByStandardName(Long userId, String standardCategory) {
        List<SpendCategory> userCategories = categoryRepository.findByUser_IdAndIsActiveTrue(userId);
        if (userCategories.isEmpty()) return null;

        String stdLower = standardCategory.toLowerCase();

        // Exact match
        for (SpendCategory cat : userCategories) {
            if (cat.getName().equalsIgnoreCase(standardCategory)) return cat;
        }

        // Contains match
        for (SpendCategory cat : userCategories) {
            if (cat.getName().toLowerCase().contains(stdLower)) return cat;
        }

        // Reverse contains
        for (SpendCategory cat : userCategories) {
            String catLower = cat.getName().toLowerCase();
            if (stdLower.contains(catLower) && catLower.length() >= 3) return cat;
        }

        return null;
    }

    private String buildDescription(Transaction transaction) {
        StringBuilder sb = new StringBuilder();
        if (transaction.getDescription() != null) sb.append(transaction.getDescription());
        if (transaction.getRemarks() != null) sb.append(" ").append(transaction.getRemarks());
        return sb.toString().trim();
    }

    private String normalizeText(String text) {
        if (text == null) return "";
        return text.toLowerCase()
            .replaceAll("^(upi|imps|neft|rtgs)[-/]", "")
            .replaceAll("\\b\\d{8,}\\b", "")
            .replaceAll("[^a-z0-9\\s@]", " ")
            .replaceAll("\\s+", " ")
            .trim();
    }

    private String truncate(String text, int len) {
        if (text == null) return "";
        return text.length() > len ? text.substring(0, len) + "..." : text;
    }

    public List<String> getAvailableCategories() {
        return STANDARD_CATEGORIES;
    }

    public int getTotalRuleCount() {
        return KEYWORD_TO_CATEGORY.size();
    }
}
