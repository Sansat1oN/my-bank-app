import org.springframework.cloud.contract.spec.Contract

Contract.make {
    request {
        method POST()
        url '/internal/accounts/transfers'
        headers {
            contentType(applicationJson())
            header 'Authorization', value(consumer(regex('Bearer [^ ]+')), producer('Bearer transfer-token'))
        }
        body(sender: 'andrey', recipient: 'diana', amount: 100.01)
    }
    response {
        status 409
    }
}
