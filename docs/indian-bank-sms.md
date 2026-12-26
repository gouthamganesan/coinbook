# Indian financial SMS recognition research

Researched 10 November 2026 for Chit. These are recognition cues, not a complete or bank-certified template catalogue. No private inbox content was sent to online research tools.

## Evidence and implementation implications

TRAI defines header suffixes -P, -S, -T and -G. Normalize the transport prefix and optional category suffix, while accepting older headers. Do not use a suffix as proof that a message represents a completed transaction or is authentic. Source: https://cms.trai.gov.in/sites/default/files/2025-02/Regulation_12022025_0.pdf

Public parser implementations identify bank aliases such as HDFCBK, ICICIB/ICICIT, SBIINB/SBIBNK, AXISBK, KOTAKB, IDFCBK, FEDBK, YESBK, INDBNK, DBSBNK, PNBSMS, BARBSM and CNRBNK. Alert grammar varies: sent/from-account, spent/using-card, account-debited/recipient-credited. Treat sender aliases as recall hints; do not require exact sender matches. Source: https://github.com/rahatsayyed/BankSMSParser . This project is AGPL; use research findings, not copied implementation code.

HDFC states account/debit-card transaction alerts can carry available balances. Separate the completed transaction amount from balance, credit limit, outstanding bill, cumulative spending and rewards amounts. Source: https://www.hdfc.bank.in/blogs/payzapp/how-to-check-bank-balance-on-payzapp

Kotak documents pre-debit notifications sent 24 hours before a recurring charge. A mandate registration, payment request, reminder or future debit is not an executed expense. Source: https://www.kotak.bank.in/en/get-help/recurring-payments.html

Public test fixtures show card spending and ATM alerts with several numeric fields. Currency amounts, account suffixes, references, dates and phone numbers have different roles. ATM withdrawals move money into cash; card-bill payments settle previously recorded spending. Keep these out of automatic expense totals or request review. Source: https://github.com/ikppramesh/EveryPaisa/blob/main/TEST_TRANSACTIONS.md

The Indian Payment SMS Corpus covers positive and negative cases and uses integer paise labels. Its authors explicitly call it synthetic/redacted, not verified real-user messages. It is useful for coverage design, not evidence of production accuracy. Source: https://github.com/skyaara/indian-payment-sms-dataset . Dataset authors request credit to SplitEasy contributors / Indian Payment SMS Corpus under CC BY 4.0.

## Extraction contract

Use message-received time only as a fallback. Preserve explicit transaction dates, masked account/card, merchant/VPA, reference and source text. Nano should return which source span is the transaction amount; deterministic code validates that span and converts INR into integer paise. A bare reference number is never money. Foreign currency must remain foreign or enter review; no silent INR relabelling.

Classify completed debit, credit, refund, reversal, transfer, cash withdrawal and nontransaction separately. Recipient-credit language inside a payer debit does not mean user income. A credit-card payment is not new income or a second expense. Reversal and refund accounting must avoid fabricated negative spending or earnings. Unknown category does not justify inventing a merchant. Any insufficient or conflicting evidence enters review.

Read all received SMS with permission. Skip clear OTP secrets locally. A broad sender/content gate can prioritise messages, but an unfamiliar grammar must not disappear silently: show scanned, skipped, review, imported and failed counts. Stable message identity prevents rescanning duplicates; references plus account/direction/amount can identify multiple notifications for one transaction. Do not merge solely because amount and day match.

## Runtime constraint

Google permits ML Kit GenAI inference only while the app is the top foreground application, including a block on foreground-service use. Persist work before inference, pause on backgrounding, resume on return, and back off on BUSY/quota errors. Source: https://developers.google.com/ml-kit/genai#background_usage

## Verification

Use independently authored synthetic examples across grammar families, multiple-amount ambiguity, recipient-credit wording, future mandates, OTP, bill reminders, card repayments, refunds/reversals, repeated references and foreign currency. Synthetic tests do not establish accuracy on the user's inbox. Report actual on-device import counts and unresolved review items.
