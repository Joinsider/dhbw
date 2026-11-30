// SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
// SPDX-License-Identifier: AGPL-3.0-or-later

import Foundation
import Shared

#if os(iOS)
import CoreNFC

/// CoreNFC reader for InterCard MIFARE DESFire student IDs.
///
/// APDU construction and response parsing stay in Kotlin (`InterCardProtocol`) so Android and iOS
/// share one protocol implementation. This class only manages `NFCTagReaderSession` and normalises
/// `.miFare` and `.iso7816` responses into `DesfireResponse`.
@MainActor
final class IosMensaCardScanner: NSObject, NFCTagReaderSessionDelegate {

    static var isAvailable: Bool {
        NFCTagReaderSession.readingAvailable
    }

    private var session: NFCTagReaderSession?
    private var onResult: ((MensaCardBalance) -> Void)?
    private var onError: ((MensaCardError) -> Void)?
    private var onCancel: (() -> Void)?
    private var finished = false

    func startScan(
        onResult: @escaping (MensaCardBalance) -> Void,
        onError: @escaping (MensaCardError) -> Void,
        onCancel: @escaping () -> Void
    ) {
        guard Self.isAvailable else {
            onError(MensaCardErrorNfcUnavailable.shared)
            return
        }

        self.onResult = onResult
        self.onError = onError
        self.onCancel = onCancel
        self.finished = false

        let readerSession = NFCTagReaderSession(pollingOption: .iso14443, delegate: self)
        readerSession?.alertMessage = String(localized: "mensaCard.scanning.prompt")
        self.session = readerSession
        readerSession?.begin()
    }

    func cancelScan() {
        finished = true
        session?.invalidate()
        session = nil
    }

    nonisolated func tagReaderSessionDidBecomeActive(_ session: NFCTagReaderSession) {}

    nonisolated func tagReaderSession(_ session: NFCTagReaderSession, didInvalidateWithError error: Error) {
        let nsError = error as NSError
        let isUserCancel =
            nsError.domain == NFCErrorDomain &&
            nsError.code == NFCReaderError.Code.readerSessionInvalidationErrorUserCanceled.rawValue

        Task { @MainActor [weak self] in
            guard let self, !self.finished else { return }
            self.finished = true
            self.session = nil
            if isUserCancel {
                self.onCancel?()
            } else {
                self.onError?(MensaCardErrorReadFailed(hint: error.localizedDescription))
            }
        }
    }

    nonisolated func tagReaderSession(_ session: NFCTagReaderSession, didDetect tags: [NFCTag]) {
        guard let tag = tags.first else { return }
        session.connect(to: tag) { [weak self] error in
            if let error {
                self?.failSession(session, error: MensaCardErrorReadFailed(hint: error.localizedDescription))
                return
            }

            let uidData: Data
            switch tag {
            case let .miFare(miFareTag):
                uidData = miFareTag.identifier
            case let .iso7816(isoTag):
                uidData = isoTag.identifier
            default:
                self?.failSession(session, error: MensaCardErrorNotSupportedCard.shared)
                return
            }

            let selectApdu = InterCardProtocol.shared.selectApplicationApdu().toNSData() as Data
            self?.sendApdu(tag: tag, apdu: selectApdu) { selectResp in
                guard let selectResp else {
                    self?.failSession(session, error: MensaCardErrorTagLost.shared)
                    return
                }
                guard selectResp.isOk else {
                    self?.failSession(session, error: MensaCardErrorNotSupportedCard.shared)
                    return
                }

                let valueApdu = InterCardProtocol.shared.getValueApdu().toNSData() as Data
                self?.sendApdu(tag: tag, apdu: valueApdu) { valueResp in
                    guard let valueResp else {
                        self?.failSession(session, error: MensaCardErrorTagLost.shared)
                        return
                    }

                    let settingsApdu = InterCardProtocol.shared.getFileSettingsApdu().toNSData() as Data
                    self?.sendApdu(tag: tag, apdu: settingsApdu) { settingsResp in
                        let uidBytes = NSDataBridgeKt.toByteArray(uidData)
                        let result = InterCardProtocol.shared.buildBalanceFromResponses(
                            uid: uidBytes,
                            selectResponse: selectResp,
                            valueResponse: valueResp,
                            fileSettingsResponse: settingsResp,
                            now: TimeHelper.shared.now()
                        )

                        switch result {
                        case let success as MensaCardReadResultSuccess:
                            let balanceText = MensaModelsKt.formatMilliEuro(milliEuro: success.balance.balanceMilliEuro)
                            session.alertMessage = balanceText
                            Task { @MainActor [weak self] in
                                guard let self else { return }
                                self.finished = true
                                self.session = nil
                                session.invalidate()
                                self.onResult?(success.balance)
                            }
                        case let failure as MensaCardReadResultFailure:
                            self?.failSession(session, error: failure.error)
                        default:
                            self?.failSession(session, error: MensaCardErrorReadFailed(hint: "Unknown result"))
                        }
                    }
                }
            }
        }
    }

    nonisolated private func sendApdu(
        tag: NFCTag,
        apdu: Data,
        completion: @escaping (InterCardProtocol.DesfireResponse?) -> Void
    ) {
        switch tag {
        case let .miFare(miFareTag):
            miFareTag.sendMiFareCommand(commandPacket: apdu) { data, error in
                guard error == nil else {
                    completion(nil)
                    return
                }
                let raw = NSDataBridgeKt.toByteArray(data)
                completion(InterCardProtocol.DesfireResponse.companion.fromRawResponse(raw: raw))
            }
        case let .iso7816(isoTag):
            guard let isoApdu = NFCISO7816APDU(data: apdu) else {
                completion(nil)
                return
            }
            isoTag.sendCommand(apdu: isoApdu) { data, sw1, sw2, error in
                guard error == nil else {
                    completion(nil)
                    return
                }
                let payload = NSDataBridgeKt.toByteArray(data)
                completion(
                    InterCardProtocol.DesfireResponse(
                        payload: payload,
                        sw1: Int32(sw1),
                        sw2: Int32(sw2)
                    )
                )
            }
        default:
            completion(nil)
        }
    }

    nonisolated private func failSession(_ session: NFCTagReaderSession, error: MensaCardError) {
        session.invalidate(errorMessage: error.userMessage)
        Task { @MainActor [weak self] in
            guard let self, !self.finished else { return }
            self.finished = true
            self.session = nil
            self.onError?(error)
        }
    }
}
#else
@MainActor
final class IosMensaCardScanner {
    static let isAvailable = false

    func startScan(
        onResult: @escaping (MensaCardBalance) -> Void,
        onError: @escaping (MensaCardError) -> Void,
        onCancel: @escaping () -> Void
    ) {
        onError(MensaCardErrorNfcUnavailable.shared)
    }

    func cancelScan() {}
}
#endif
