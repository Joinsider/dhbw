// SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
// SPDX-License-Identifier: AGPL-3.0-or-later

import SwiftUI

#if os(macOS)
import AppKit

/// Hosts horizontal SwiftUI content in an AppKit `NSScrollView` so macOS users can scroll with:
/// 1. the horizontal scrollbar,
/// 2. two-finger horizontal swipe OR vertical mouse-wheel scrolling, and
/// 3. left-click-and-drag without accidentally triggering chip clicks.
struct HorizontalDragScrollView<Content: View>: NSViewRepresentable {

    let content: Content

    init(@ViewBuilder content: () -> Content) {
        self.content = content()
    }

    func makeNSView(context: Context) -> HorizontalDragNSScrollView<Content> {
        HorizontalDragNSScrollView(rootView: content)
    }

    func updateNSView(_ nsView: HorizontalDragNSScrollView<Content>, context: Context) {
        nsView.updateContent(content)
    }
}

final class HorizontalDragNSScrollView<Content: View>: NSScrollView {

    private let hostingView: NSHostingView<Content>
    private nonisolated(unsafe) var eventMonitor: Any?

    private var isTrackingDrag = false
    private var didDrag = false
    private var dragStartWindowX: CGFloat = 0
    private var initialOriginX: CGFloat = 0

    init(rootView: Content) {
        self.hostingView = NSHostingView(rootView: rootView)
        super.init(frame: .zero)

        hasHorizontalScroller = true
        hasVerticalScroller = false
        autohidesScrollers = true
        scrollerStyle = .overlay
        drawsBackground = false
        borderType = .noBorder
        documentView = hostingView

        installDragMonitor()
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) {
        fatalError("init(coder:) has not been implemented")
    }

    deinit {
        if let eventMonitor {
            NSEvent.removeMonitor(eventMonitor)
        }
    }

    func updateContent(_ rootView: Content) {
        hostingView.rootView = rootView
        syncDocumentSize()
    }

    override func layout() {
        super.layout()
        syncDocumentSize()
    }

    private func syncDocumentSize() {
        let fitting = hostingView.fittingSize
        let targetWidth = max(fitting.width, contentView.bounds.width)
        let targetHeight = max(fitting.height, contentView.bounds.height)
        if hostingView.frame.size != NSSize(width: targetWidth, height: targetHeight) {
            hostingView.frame = NSRect(x: 0, y: 0, width: targetWidth, height: targetHeight)
        }
    }

    override func scrollWheel(with event: NSEvent) {
        let maxScrollX = max(0, hostingView.frame.width - contentView.bounds.width)
        guard maxScrollX > 0.5 else {
            super.scrollWheel(with: event)
            return
        }

        let useHorizontal = abs(event.scrollingDeltaX) > abs(event.scrollingDeltaY)
        let rawDelta = useHorizontal ? event.scrollingDeltaX : event.scrollingDeltaY
        guard rawDelta != 0 else {
            super.scrollWheel(with: event)
            return
        }

        let scale: CGFloat = event.hasPreciseScrollingDeltas ? 1.0 : 20.0
        scrollToX(contentView.bounds.origin.x - rawDelta * scale)
    }

    private func scrollToX(_ targetX: CGFloat) {
        let maxScrollX = max(0, hostingView.frame.width - contentView.bounds.width)
        let clampedX = min(max(0, targetX), maxScrollX)
        contentView.scroll(to: NSPoint(x: clampedX, y: 0))
        reflectScrolledClipView(contentView)
    }

    private func installDragMonitor() {
        eventMonitor = NSEvent.addLocalMonitorForEvents(
            matching: [.leftMouseDown, .leftMouseDragged, .leftMouseUp]
        ) { [weak self] event in
            MainActor.assumeIsolated {
                guard let self else { return event }
                return self.handleMouseEvent(event)
            }
        }
    }

    private func handleMouseEvent(_ event: NSEvent) -> NSEvent? {
        guard let window, event.window === window else { return event }

        switch event.type {
        case .leftMouseDown:
            let pointInView = convert(event.locationInWindow, from: nil)
            guard bounds.contains(pointInView) else { return event }

            // Let native scrollbar thumb dragging work uninterrupted.
            if let scroller = horizontalScroller, !scroller.isHidden {
                let pointInScroller = scroller.convert(event.locationInWindow, from: nil)
                if scroller.bounds.contains(pointInScroller) {
                    return event
                }
            }

            isTrackingDrag = true
            didDrag = false
            dragStartWindowX = event.locationInWindow.x
            initialOriginX = contentView.bounds.origin.x
            return event

        case .leftMouseDragged:
            guard isTrackingDrag else { return event }
            let dx = event.locationInWindow.x - dragStartWindowX
            if !didDrag && abs(dx) > 4 {
                didDrag = true
            }
            if didDrag {
                scrollToX(initialOriginX - dx)
                return nil
            }
            return event

        case .leftMouseUp:
            guard isTrackingDrag else { return event }
            isTrackingDrag = false
            if didDrag {
                didDrag = false
                return nil
            }
            return event

        default:
            return event
        }
    }
}
#endif
